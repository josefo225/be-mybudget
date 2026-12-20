package com.shk.mybudget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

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

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

	private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final int MAX_DEPTH = 4;

	@Mock
	private CategoryRepository categoryRepository;
	@Mock
	private CategoryMapper categoryMapper;
	@Mock
	private CurrentUser currentUser;

	private CategoryService service;

	@BeforeEach
	void setUp() {
		service = new CategoryService(categoryRepository, categoryMapper, currentUser,
				new MybudgetProperties(new MybudgetProperties.Category(MAX_DEPTH), null));
		// Not every test reaches the user lookup.
		lenient().when(currentUser.id()).thenReturn(USER_ID);
	}

	// --- tree ---

	@Test
	void treeNestsChildrenAndSortsEachLevelByName() {
		Category home = category(1L, "Home", null);
		Category food = category(2L, "food", null);
		Category restaurants = category(3L, "Restaurants", food);
		Category groceries = category(4L, "Groceries", food);
		Category supermarket = category(5L, "Supermarket", groceries);
		givenCategories(home, restaurants, supermarket, food, groceries);
		mapTreeNodes();

		List<CategoryTreeResponse> tree = service.tree(null, null);

		assertThat(tree).extracting(CategoryTreeResponse::name).containsExactly("food", "Home");
		CategoryTreeResponse foodNode = tree.get(0);
		assertThat(foodNode.children()).extracting(CategoryTreeResponse::name)
				.containsExactly("Groceries", "Restaurants");
		assertThat(foodNode.children().get(0).children()).extracting(CategoryTreeResponse::name)
				.containsExactly("Supermarket");
		assertThat(tree.get(1).children()).isEmpty();
	}

	@Test
	void treeWithActiveFilterKeepsThePathOfEachMatch() {
		Category food = category(1L, "Food", null);
		Category closedChild = category(2L, "Old", food);
		closedChild.setActive(false);
		givenCategories(food, closedChild);
		mapTreeNodes();

		List<CategoryTreeResponse> closed = service.tree(false, null);
		assertThat(closed).extracting(CategoryTreeResponse::name).containsExactly("Food");
		assertThat(closed.get(0).children()).extracting(CategoryTreeResponse::name).containsExactly("Old");

		List<CategoryTreeResponse> open = service.tree(true, null);
		assertThat(open).extracting(CategoryTreeResponse::name).containsExactly("Food");
		assertThat(open.get(0).children()).isEmpty();
	}

	@Test
	void treeWithNameReturnsMatchesWithAncestorsIgnoringCase() {
		Category home = category(1L, "Home", null);
		Category furniture = category(2L, "Furniture", home);
		Category room = category(3L, "Room", furniture);
		Category garden = category(4L, "Garden", home);
		Category food = category(5L, "Food", null);
		givenCategories(home, furniture, room, garden, food);
		mapTreeNodes();

		List<CategoryTreeResponse> tree = service.tree(null, " ROOM ");

		assertThat(tree).extracting(CategoryTreeResponse::name).containsExactly("Home");
		assertThat(tree.get(0).children()).extracting(CategoryTreeResponse::name).containsExactly("Furniture");
		assertThat(tree.get(0).children().get(0).children()).extracting(CategoryTreeResponse::name)
				.containsExactly("Room");
	}

	@Test
	void treeWithNameLeavesOutChildrenThatDontMatch() {
		Category home = category(1L, "Home", null);
		Category furniture = category(2L, "Furniture", home);
		Category room = category(3L, "Room", furniture);
		givenCategories(home, furniture, room);
		mapTreeNodes();

		List<CategoryTreeResponse> tree = service.tree(null, "furn");

		assertThat(tree.get(0).children()).extracting(CategoryTreeResponse::name).containsExactly("Furniture");
		assertThat(tree.get(0).children().get(0).children()).isEmpty();
	}

	@Test
	void treeWithNameIgnoresAccents() {
		Category bedroom = category(1L, "Habitación", null);
		Category kitchen = category(2L, "Cocina", null);
		givenCategories(bedroom, kitchen);
		mapTreeNodes();

		assertThat(service.tree(null, "habitacion")).extracting(CategoryTreeResponse::name)
				.containsExactly("Habitación");
		assertThat(service.tree(null, "CÓCINA")).extracting(CategoryTreeResponse::name).containsExactly("Cocina");
	}

	@Test
	void treeWithBlankNameReturnsEverything() {
		givenCategories(category(1L, "Home", null), category(2L, "Food", null));
		mapTreeNodes();

		assertThat(service.tree(null, "  ")).extracting(CategoryTreeResponse::name).containsExactly("Food", "Home");
	}

	@Test
	void treeWithNoCategoriesIsEmpty() {
		givenCategories();

		assertThat(service.tree(null, null)).isEmpty();
	}

	// --- get ---

	@Test
	void getReturnsCategory() {
		Category category = category(1L, "Food", null);
		when(categoryRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(category));
		CategoryResponse response = response(1L);
		when(categoryMapper.toResponse(category)).thenReturn(response);

		assertThat(service.get(1L)).isEqualTo(response);
	}

	@Test
	void getUnknownOrOtherUsersCategoryThrowsNotFound() {
		when(categoryRepository.findByIdAndUserId(9L, USER_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(9L)).isInstanceOf(ResourceNotFoundException.class);
	}

	// --- create ---

	@Test
	void createRootSetsUserNoParentAndActive() {
		givenCategories(category(1L, "Food", null));
		CategoryCreateRequest request = new CategoryCreateRequest("Home", null, null);
		Category category = new Category();
		category.setActive(false);
		when(categoryMapper.toEntity(request)).thenReturn(category);
		when(categoryRepository.save(category)).thenReturn(category);
		CategoryResponse response = response(2L);
		when(categoryMapper.toResponse(category)).thenReturn(response);

		assertThat(service.create(request)).isEqualTo(response);
		assertThat(category.getUserId()).isEqualTo(USER_ID);
		assertThat(category.getParent()).isNull();
		assertThat(category.isActive()).isTrue();
	}

	@Test
	void createUnderParentAllowsNameUsedAtAnotherLevel() {
		Category food = category(1L, "Food", null);
		givenCategories(food);
		CategoryCreateRequest request = new CategoryCreateRequest("Food", null, 1L);
		Category category = new Category();
		when(categoryMapper.toEntity(request)).thenReturn(category);
		when(categoryRepository.save(category)).thenReturn(category);

		service.create(request);

		assertThat(category.getParent()).isSameAs(food);
	}

	@Test
	void createWithUnknownParentThrowsBusinessRule() {
		givenCategories(category(1L, "Food", null));

		assertThatThrownBy(() -> service.create(new CategoryCreateRequest("Groceries", null, 9L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.parentUnknown");
		verify(categoryRepository, never()).save(any());
	}

	@Test
	void createUnderClosedParentThrowsBusinessRule() {
		Category food = category(1L, "Food", null);
		food.setActive(false);
		givenCategories(food);

		assertThatThrownBy(() -> service.create(new CategoryCreateRequest("Groceries", null, 1L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.parentInactive");
		verify(categoryRepository, never()).save(any());
	}

	@Test
	void createWithSiblingNameThrowsBusinessRuleEvenIfSiblingIsClosed() {
		Category food = category(1L, "Food", null);
		Category groceries = category(2L, "Groceries", food);
		groceries.setActive(false);
		givenCategories(food, groceries);

		assertThatThrownBy(() -> service.create(new CategoryCreateRequest("Groceries", null, 1L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.nameTaken");
		verify(categoryRepository, never()).save(any());
	}

	// --- update ---

	@Test
	void updateMovesUnderNewParent() {
		Category food = category(1L, "Food", null);
		Category home = category(2L, "Home", null);
		Category groceries = category(3L, "Groceries", food);
		givenCategories(food, home, groceries);
		CategoryUpdateRequest request = new CategoryUpdateRequest("Groceries", null, 2L, 0L);
		when(categoryRepository.saveAndFlush(groceries)).thenReturn(groceries);
		CategoryResponse response = response(3L);
		when(categoryMapper.toResponse(groceries)).thenReturn(response);

		assertThat(service.update(3L, request)).isEqualTo(response);
		verify(categoryMapper).update(request, groceries);
		assertThat(groceries.getParent()).isSameAs(home);
	}

	@Test
	void updateWithNullParentMakesItRoot() {
		Category food = category(1L, "Food", null);
		Category groceries = category(2L, "Groceries", food);
		givenCategories(food, groceries);
		when(categoryRepository.saveAndFlush(groceries)).thenReturn(groceries);

		service.update(2L, new CategoryUpdateRequest("Groceries", null, null, 0L));

		assertThat(groceries.getParent()).isNull();
	}

	@Test
	void updateKeepingClosedParentIsAllowed() {
		Category food = category(1L, "Food", null);
		food.setActive(false);
		Category groceries = category(2L, "Groceries", food);
		groceries.setActive(false);
		givenCategories(food, groceries);
		when(categoryRepository.saveAndFlush(groceries)).thenReturn(groceries);

		service.update(2L, new CategoryUpdateRequest("Market", null, 1L, 0L));

		assertThat(groceries.getParent()).isSameAs(food);
	}

	@Test
	void updateUnderOwnDescendantThrowsCycle() {
		Category home = category(1L, "Home", null);
		Category utilities = category(2L, "Utilities", home);
		Category electricity = category(3L, "Electricity", utilities);
		givenCategories(home, utilities, electricity);

		assertThatThrownBy(() -> service.update(1L, new CategoryUpdateRequest("Home", null, 3L, 0L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.parentCycle");
		assertThat(home.getParent()).isNull();
		verify(categoryRepository, never()).saveAndFlush(any());
	}

	@Test
	void updateUnderItselfThrowsCycle() {
		givenCategories(category(1L, "Home", null));

		assertThatThrownBy(() -> service.update(1L, new CategoryUpdateRequest("Home", null, 1L, 0L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.parentCycle");
		verify(categoryRepository, never()).saveAndFlush(any());
	}

	@Test
	void updateWithSiblingNameThrowsBusinessRuleButOwnNameIsFine() {
		Category food = category(1L, "Food", null);
		Category home = category(2L, "Home", null);
		givenCategories(food, home);
		when(categoryRepository.saveAndFlush(home)).thenReturn(home);

		assertThatThrownBy(() -> service.update(2L, new CategoryUpdateRequest("Food", null, null, 0L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.nameTaken");

		service.update(2L, new CategoryUpdateRequest("Home", "Edited", null, 0L));
		verify(categoryRepository).saveAndFlush(home);
	}

	@Test
	void updateWithStaleVersionThrowsConflictAndSavesNothing() {
		givenCategories(category(1L, "Food", null));

		assertThatThrownBy(() -> service.update(1L, new CategoryUpdateRequest("Food", null, null, 5L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		verify(categoryMapper, never()).update(any(), any());
		verify(categoryRepository, never()).saveAndFlush(any());
	}

	@Test
	void updateUnknownCategoryThrowsNotFound() {
		givenCategories();

		assertThatThrownBy(() -> service.update(9L, new CategoryUpdateRequest("Food", null, null, 0L)))
				.isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void updateMovingNextToSiblingWithSameNameThrowsBusinessRule() {
		Category food = category(1L, "Food", null);
		Category foodGroceries = category(2L, "Groceries", food);
		Category home = category(3L, "Home", null);
		Category homeGroceries = category(4L, "Groceries", home);
		givenCategories(food, foodGroceries, home, homeGroceries);

		assertThatThrownBy(() -> service.update(4L, new CategoryUpdateRequest("Groceries", null, 1L, 0L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.nameTaken");
		assertThat(homeGroceries.getParent()).isSameAs(home);
		verify(categoryRepository, never()).saveAndFlush(any());
	}

	// --- depth ---

	@Test
	void createAtMaxDepthIsAllowedButBelowItThrowsBusinessRule() {
		Category level1 = category(1L, "L1", null);
		Category level2 = category(2L, "L2", level1);
		Category level3 = category(3L, "L3", level2);
		Category level4 = category(4L, "L4", level3);
		givenCategories(level1, level2, level3, level4);
		Category created = new Category();
		when(categoryMapper.toEntity(any())).thenReturn(created);
		when(categoryRepository.save(created)).thenReturn(created);

		service.create(new CategoryCreateRequest("Other L4", null, 3L));
		assertThat(created.getParent()).isSameAs(level3);

		assertThatThrownBy(() -> service.create(new CategoryCreateRequest("L5", null, 4L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.maxDepth")
				.hasFieldOrPropertyWithValue("args", Map.of("maxDepth", MAX_DEPTH));
	}

	@Test
	void moveCountsTheWholeSubtree() {
		// A > B > C (B's subtree has 2 levels) and X > Y > Z.
		Category a = category(1L, "A", null);
		Category b = category(2L, "B", a);
		Category c = category(3L, "C", b);
		Category x = category(4L, "X", null);
		Category y = category(5L, "Y", x);
		Category z = category(6L, "Z", y);
		givenCategories(a, b, c, x, y, z);

		// Under Z: B would be level 4 and C level 5.
		assertThatThrownBy(() -> service.update(2L, new CategoryUpdateRequest("B", null, 6L, 0L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.maxDepth");
		assertThat(b.getParent()).isSameAs(a);

		// Under Y: B is level 3 and C level 4.
		when(categoryRepository.saveAndFlush(b)).thenReturn(b);
		service.update(2L, new CategoryUpdateRequest("B", null, 5L, 0L));
		assertThat(b.getParent()).isSameAs(y);
	}

	// --- changeActive ---

	@Test
	void closeClosesAllDescendantsButNotOthers() {
		Category home = category(1L, "Home", null);
		Category utilities = category(2L, "Utilities", home);
		Category electricity = category(3L, "Electricity", utilities);
		Category food = category(4L, "Food", null);
		givenCategories(home, utilities, electricity, food);
		when(categoryRepository.saveAndFlush(home)).thenReturn(home);

		service.changeActive(1L, new CategoryActiveRequest(false, 0L));

		assertThat(home.isActive()).isFalse();
		assertThat(utilities.isActive()).isFalse();
		assertThat(electricity.isActive()).isFalse();
		assertThat(food.isActive()).isTrue();
		verify(categoryRepository).saveAll(List.of(utilities, electricity));
	}

	@Test
	void reopenReopensOnlyTheCategory() {
		Category home = category(1L, "Home", null);
		home.setActive(false);
		Category utilities = category(2L, "Utilities", home);
		utilities.setActive(false);
		givenCategories(home, utilities);
		when(categoryRepository.saveAndFlush(home)).thenReturn(home);

		service.changeActive(1L, new CategoryActiveRequest(true, 0L));

		assertThat(home.isActive()).isTrue();
		assertThat(utilities.isActive()).isFalse();
	}

	@Test
	void reopenUnderClosedParentThrowsBusinessRule() {
		Category home = category(1L, "Home", null);
		home.setActive(false);
		Category utilities = category(2L, "Utilities", home);
		utilities.setActive(false);
		givenCategories(home, utilities);

		assertThatThrownBy(() -> service.changeActive(2L, new CategoryActiveRequest(true, 0L)))
				.isInstanceOf(BusinessRuleException.class)
				.hasFieldOrPropertyWithValue("code", "category.parentInactive");
		assertThat(utilities.isActive()).isFalse();
		verify(categoryRepository, never()).saveAndFlush(any());
	}

	@Test
	void changeActiveWithStaleVersionThrowsConflictAndSavesNothing() {
		Category food = category(1L, "Food", null);
		givenCategories(food);

		assertThatThrownBy(() -> service.changeActive(1L, new CategoryActiveRequest(false, 3L)))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
		assertThat(food.isActive()).isTrue();
		verify(categoryRepository, never()).saveAndFlush(any());
	}

	@Test
	void branchIdsAreTheCategoryAndItsDescendants() {
		Category food = category(1L, "Food", null);
		Category groceries = category(2L, "Groceries", food);
		givenCategories(food, groceries, category(3L, "Supermarket", groceries), category(4L, "Home", null));

		assertThat(service.branchIds(1L)).containsExactlyInAnyOrder(1L, 2L, 3L);
		assertThat(service.branchIds(3L)).containsExactly(3L);
		assertThat(service.branchIds(9L)).containsExactly(9L);
	}

	private void givenCategories(Category... categories) {
		when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(categories));
	}

	/** Answers like the real mapper, so the test sees the tree the service builds. */
	@SuppressWarnings("unchecked")
	private void mapTreeNodes() {
		when(categoryMapper.toTreeResponse(any(Category.class), anyList())).thenAnswer(invocation -> {
			Category category = invocation.getArgument(0);
			List<CategoryTreeResponse> children = invocation.getArgument(1);
			return new CategoryTreeResponse(category.getId(), category.getName(), null, null,
					category.isActive(), category.getVersion(), children);
		});
	}

	private static Category category(Long id, String name, Category parent) {
		Category category = new Category();
		category.setId(id);
		category.setUserId(USER_ID);
		category.setName(name);
		category.setParent(parent);
		return category;
	}

	private static CategoryResponse response(Long id) {
		return new CategoryResponse(id, "Name", null, null, true, 1);
	}
}
