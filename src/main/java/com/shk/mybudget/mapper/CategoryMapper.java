package com.shk.mybudget.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import com.shk.mybudget.dto.request.CategoryCreateRequest;
import com.shk.mybudget.dto.request.CategoryUpdateRequest;
import com.shk.mybudget.dto.response.CategoryResponse;
import com.shk.mybudget.dto.response.CategoryTreeResponse;
import com.shk.mybudget.entity.Category;

@Mapper
public interface CategoryMapper {

	@Mapping(target = "parentId", source = "parent.id")
	CategoryResponse toResponse(Category category);

	/** The children are already mapped by the service, which builds the tree. */
	@Mapping(target = "parentId", source = "category.parent.id")
	CategoryTreeResponse toTreeResponse(Category category, List<CategoryTreeResponse> children);

	/** User, parent and the managed fields are set by the service or JPA. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "parent", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	Category toEntity(CategoryCreateRequest request);

	/** The parent is set by the service; the request's version is only checked, never copied. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "parent", ignore = true)
	@Mapping(target = "active", ignore = true)
	@Mapping(target = "version", ignore = true)
	void update(CategoryUpdateRequest request, @MappingTarget Category category);
}
