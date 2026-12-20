package com.shk.mybudget.service;

import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.shk.mybudget.config.CurrentUser;
import com.shk.mybudget.config.MybudgetProperties;
import com.shk.mybudget.dto.request.CategoryActiveRequest;
import com.shk.mybudget.dto.request.CategoryCreateRequest;
import com.shk.mybudget.dto.request.CategoryUpdateRequest;
import com.shk.mybudget.dto.response.CategoryResponse;
import com.shk.mybudget.dto.response.CategoryTreeResponse;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.mapper.CategoryMapper;
import com.shk.mybudget.repository.CategoryRepository;

/**
 * The current user's category tree (any depth). Writes load all the user's categories once
 * and check the tree rules in memory:
 * <ul>
 * <li>a parent must exist, belong to the user and be open;</li>
 * <li>a category can't be moved under itself or one of its descendants (a cycle);</li>
 * <li>the tree is at most {@code mybudget.category.max-depth} levels deep (a moved category
 * takes its descendants with it);</li>
 * <li>names are unique among siblings, closed categories included;</li>
 * <li>closing a category closes its descendants; reopening it reopens only itself, and only
 * when its parent is open.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class CategoryService {

	private static final Logger log = LoggerFactory.getLogger(CategoryService.class);

	private static final Comparator<Category> BY_NAME = Comparator
			.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER)
			.thenComparing(Category::getName);

	private final CategoryRepository categoryRepository;
	private final CategoryMapper categoryMapper;
	private final CurrentUser currentUser;
	private final int maxDepth;

	public CategoryService(CategoryRepository categoryRepository, CategoryMapper categoryMapper,
			CurrentUser currentUser, MybudgetProperties properties) {
		this.categoryRepository = categoryRepository;
		this.categoryMapper = categoryMapper;
		this.currentUser = currentUser;
		this.maxDepth = properties.category().maxDepth();
	}

	/**
	 * The user's categories as a tree, each level sorted by name. The filters choose the
	 * matching categories; each match is returned with all its ancestors (even if they don't
	 * match), so it keeps its path. Children of a match are returned only if they match too.
	 *
	 * @param active optional filter: {@code null} matches open and closed categories
	 * @param name   optional filter: part of the name, ignoring case and accents
	 */
	public List<CategoryTreeResponse> tree(Boolean active, String name) {
		Map<Long, Category> categories = loadAll();
		String search = name == null || name.isBlank() ? null : normalize(name.strip());
		Set<Long> shownIds = new HashSet<>();
		for (Category category : categories.values()) {
			boolean matches = (active == null || category.isActive() == active)
					&& (search == null || normalize(category.getName()).contains(search));
			if (matches) {
				for (Category current = category; current != null; current = categories.get(parentId(current))) {
					shownIds.add(current.getId());
				}
			}
		}
		List<Category> shown = categories.values().stream()
				.filter(category -> shownIds.contains(category.getId()))
				.toList();
		List<Category> roots = shown.stream().filter(category -> category.getParent() == null).toList();
		return toTree(roots, childrenByParentId(shown));
	}

	public CategoryResponse get(Long id) {
		Category category = categoryRepository.findByIdAndUserId(id, currentUser.id())
				.orElseThrow(() -> new ResourceNotFoundException("Category", id));
		return categoryMapper.toResponse(category);
	}

	/**
	 * A category's id and those of all its descendants, to filter by a whole branch. An unknown
	 * category gives only its own id (it matches nothing).
	 */
	public Set<Long> branchIds(Long id) {
		Map<Long, Category> categories = loadAll();
		Set<Long> ids = new HashSet<>();
		ids.add(id);
		if (categories.containsKey(id)) {
			descendants(categories.get(id), categories.values()).forEach(category -> ids.add(category.getId()));
		}
		return ids;
	}

	@Transactional
	public CategoryResponse create(CategoryCreateRequest request) {
		Map<Long, Category> categories = loadAll();
		Category parent = request.parentId() == null ? null : openParent(request.parentId(), categories);
		checkDepth(parent, 1, categories);
		checkNameFree(categories.values(), request.parentId(), request.name(), null);
		Category category = categoryMapper.toEntity(request);
		category.setUserId(currentUser.id());
		category.setParent(parent);
		category.setActive(true);
		Category saved = categoryRepository.save(category);
		log.info("Category created: id={}, parentId={}", saved.getId(), request.parentId());
		return categoryMapper.toResponse(saved);
	}

	@Transactional
	public CategoryResponse update(Long id, CategoryUpdateRequest request) {
		Map<Long, Category> categories = loadAll();
		Category category = find(id, categories);
		checkVersion(category, request.version());
		Category parent = category.getParent();
		boolean moved = !Objects.equals(request.parentId(), parentId(category));
		if (moved) {
			parent = request.parentId() == null ? null : openParent(request.parentId(), categories);
			checkNoCycle(category, parent, categories);
			// Its descendants move with it, so the whole subtree must fit under the new parent.
			checkDepth(parent, height(category, childrenByParentId(categories.values())), categories);
		}
		checkNameFree(categories.values(), request.parentId(), request.name(), id);
		categoryMapper.update(request, category);
		category.setParent(parent);
		CategoryResponse response = save(category);
		log.info("Category updated: id={}, parentId={}", id, request.parentId());
		return response;
	}

	@Transactional
	public CategoryResponse changeActive(Long id, CategoryActiveRequest request) {
		Map<Long, Category> categories = loadAll();
		Category category = find(id, categories);
		checkVersion(category, request.version());
		if (request.active()) {
			Category parent = categories.get(parentId(category));
			if (parent != null && !parent.isActive()) {
				throw parentInactive(parent.getId());
			}
			category.setActive(true);
			CategoryResponse response = save(category);
			log.info("Category reopened: id={}", id);
			return response;
		}
		List<Category> descendants = descendants(category, categories.values());
		descendants.forEach(descendant -> descendant.setActive(false));
		categoryRepository.saveAll(descendants);
		category.setActive(false);
		CategoryResponse response = save(category);
		log.info("Category closed: id={} ({} descendants)", id, descendants.size());
		return response;
	}

	private Map<Long, Category> loadAll() {
		return categoryRepository.findByUserId(currentUser.id()).stream()
				.collect(Collectors.toMap(Category::getId, Function.identity()));
	}

	private static Category find(Long id, Map<Long, Category> categories) {
		Category category = categories.get(id);
		if (category == null) {
			throw new ResourceNotFoundException("Category", id);
		}
		return category;
	}

	private static Category openParent(Long parentId, Map<Long, Category> categories) {
		Category parent = categories.get(parentId);
		if (parent == null) {
			throw new BusinessRuleException("category.parentUnknown", "Unknown parent category: " + parentId,
					Map.of("parentId", parentId));
		}
		if (!parent.isActive()) {
			throw parentInactive(parentId);
		}
		return parent;
	}

	private static BusinessRuleException parentInactive(Long parentId) {
		return new BusinessRuleException("category.parentInactive", "The parent category is closed: " + parentId,
				Map.of("parentId", parentId));
	}

	/** Walks up from the new parent: reaching the category itself means a cycle. */
	private static void checkNoCycle(Category category, Category newParent, Map<Long, Category> categories) {
		for (Category current = newParent; current != null; current = categories.get(parentId(current))) {
			if (current.getId().equals(category.getId())) {
				throw new BusinessRuleException("category.parentCycle",
						"A category can't be moved under itself or one of its descendants",
						Map.of("parentId", newParent.getId()));
			}
		}
	}

	/**
	 * Placing a subtree of {@code subtreeHeight} levels under {@code parent} must not go past
	 * the maximum depth. A root (no parent) always fits: a stored subtree is never deeper than
	 * the maximum.
	 */
	private void checkDepth(Category parent, int subtreeHeight, Map<Long, Category> categories) {
		if (parent != null && level(parent, categories) + subtreeHeight > maxDepth) {
			throw new BusinessRuleException("category.maxDepth",
					"Categories can't be nested more than " + maxDepth + " levels", Map.of("maxDepth", maxDepth));
		}
	}

	/** Level in the tree: a root is level 1. */
	private static int level(Category category, Map<Long, Category> categories) {
		int level = 0;
		for (Category current = category; current != null; current = categories.get(parentId(current))) {
			level++;
		}
		return level;
	}

	/** Levels of the subtree that starts at {@code category}: a leaf is 1. */
	private static int height(Category category, Map<Long, List<Category>> children) {
		return 1 + children.getOrDefault(category.getId(), List.of()).stream()
				.mapToInt(child -> height(child, children))
				.max()
				.orElse(0);
	}

	/** Lower case and without accents, so "Habitación" matches "habitacion". */
	private static String normalize(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "")
				.toLowerCase(Locale.ROOT);
	}

	/** The service's check behind the database's unique (user, parent, name) constraint. */
	private static void checkNameFree(Collection<Category> categories, Long parentId, String name, Long excludedId) {
		boolean taken = categories.stream()
				.anyMatch(other -> !other.getId().equals(excludedId)
						&& Objects.equals(parentId(other), parentId)
						&& other.getName().equals(name));
		if (taken) {
			throw new BusinessRuleException("category.nameTaken",
					"A category with this name already exists at this level: " + name, Map.of("name", name));
		}
	}

	private static List<Category> descendants(Category category, Collection<Category> categories) {
		Map<Long, List<Category>> children = childrenByParentId(categories);
		List<Category> descendants = new ArrayList<>();
		Deque<Category> pending = new ArrayDeque<>(children.getOrDefault(category.getId(), List.of()));
		while (!pending.isEmpty()) {
			Category current = pending.pop();
			descendants.add(current);
			pending.addAll(children.getOrDefault(current.getId(), List.of()));
		}
		return descendants;
	}

	/** Children grouped by their parent's id, only for parents present in {@code categories}. */
	private static Map<Long, List<Category>> childrenByParentId(Collection<Category> categories) {
		Map<Long, Category> byId = categories.stream()
				.collect(Collectors.toMap(Category::getId, Function.identity()));
		Map<Long, List<Category>> children = new HashMap<>();
		for (Category category : categories) {
			Long parentId = parentId(category);
			if (parentId != null && byId.containsKey(parentId)) {
				children.computeIfAbsent(parentId, key -> new ArrayList<>()).add(category);
			}
		}
		return children;
	}

	private List<CategoryTreeResponse> toTree(List<Category> categories, Map<Long, List<Category>> children) {
		return categories.stream()
				.sorted(BY_NAME)
				.map(category -> categoryMapper.toTreeResponse(category,
						toTree(children.getOrDefault(category.getId(), List.of()), children)))
				.toList();
	}

	private static Long parentId(Category category) {
		return category.getParent() == null ? null : category.getParent().getId();
	}

	/** The client must send the version it loaded; otherwise someone changed it meanwhile. */
	private static void checkVersion(Category category, long requestVersion) {
		if (category.getVersion() != requestVersion) {
			throw new ObjectOptimisticLockingFailureException(Category.class, category.getId());
		}
	}

	/** Flushes so the response carries the new version. */
	private CategoryResponse save(Category category) {
		return categoryMapper.toResponse(categoryRepository.saveAndFlush(category));
	}
}
