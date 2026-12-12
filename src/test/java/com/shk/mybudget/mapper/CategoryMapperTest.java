package com.shk.mybudget.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.shk.mybudget.dto.request.CategoryCreateRequest;
import com.shk.mybudget.dto.request.CategoryUpdateRequest;
import com.shk.mybudget.dto.response.CategoryResponse;
import com.shk.mybudget.dto.response.CategoryTreeResponse;
import com.shk.mybudget.entity.Category;

class CategoryMapperTest {

	private final CategoryMapper mapper = Mappers.getMapper(CategoryMapper.class);

	@Test
	void toResponseMapsFieldsAndParentId() {
		Category category = category(2L, "Groceries", parent(1L));

		assertThat(mapper.toResponse(category))
				.isEqualTo(new CategoryResponse(2L, "Groceries", "Weekly", 1L, true, 3));
	}

	@Test
	void toResponseOfRootHasNullParentId() {
		assertThat(mapper.toResponse(category(1L, "Food", null)).parentId()).isNull();
	}

	@Test
	void toTreeResponseKeepsGivenChildren() {
		CategoryTreeResponse child = new CategoryTreeResponse(3L, "Supermarket", null, 2L, true, 0, List.of());

		CategoryTreeResponse node = mapper.toTreeResponse(category(2L, "Groceries", parent(1L)), List.of(child));

		assertThat(node).isEqualTo(new CategoryTreeResponse(2L, "Groceries", "Weekly", 1L, true, 3, List.of(child)));
	}

	@Test
	void toEntityCopiesOnlyRequestFields() {
		Category category = mapper.toEntity(new CategoryCreateRequest("Groceries", "Weekly", 1L));

		assertThat(category.getName()).isEqualTo("Groceries");
		assertThat(category.getDescription()).isEqualTo("Weekly");
		assertThat(category.getId()).isNull();
		assertThat(category.getUserId()).isNull();
		assertThat(category.getParent()).isNull();
	}

	@Test
	void updateCopiesFieldsButNeverVersionUserParentOrActive() {
		UUID userId = UUID.randomUUID();
		Category parent = parent(1L);
		Category category = category(2L, "Groceries", parent);
		category.setUserId(userId);
		category.setActive(false);

		mapper.update(new CategoryUpdateRequest("Market", null, 9L, 0L), category);

		assertThat(category.getName()).isEqualTo("Market");
		assertThat(category.getDescription()).isNull();
		assertThat(category.getId()).isEqualTo(2L);
		assertThat(category.getUserId()).isEqualTo(userId);
		assertThat(category.getParent()).isSameAs(parent);
		assertThat(category.isActive()).isFalse();
		assertThat(category.getVersion()).isEqualTo(3);
	}

	private static Category category(Long id, String name, Category parent) {
		Category category = new Category();
		category.setId(id);
		category.setName(name);
		category.setDescription("Weekly");
		category.setParent(parent);
		category.setVersion(3);
		return category;
	}

	private static Category parent(Long id) {
		Category parent = new Category();
		parent.setId(id);
		return parent;
	}
}
