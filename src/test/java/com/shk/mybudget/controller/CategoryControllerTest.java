package com.shk.mybudget.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.shk.mybudget.dto.request.CategoryActiveRequest;
import com.shk.mybudget.dto.request.CategoryCreateRequest;
import com.shk.mybudget.dto.request.CategoryUpdateRequest;
import com.shk.mybudget.dto.response.CategoryResponse;
import com.shk.mybudget.dto.response.CategoryTreeResponse;
import com.shk.mybudget.exception.BusinessRuleException;
import com.shk.mybudget.exception.ResourceNotFoundException;
import com.shk.mybudget.service.CategoryService;

class CategoryControllerTest {

	private static final CategoryResponse RESPONSE = new CategoryResponse(2L, "Groceries", "Weekly shopping", 1L,
			true, 0);

	private CategoryService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(CategoryService.class);
		mockMvc = ControllerTestSupport.mockMvc(new CategoryController(service));
	}

	@Test
	void treeDefaultsToAllCategoriesAndReturnsNestedChildren() throws Exception {
		CategoryTreeResponse groceries = new CategoryTreeResponse(2L, "Groceries", null, 1L, true, 0, List.of());
		CategoryTreeResponse food = new CategoryTreeResponse(1L, "Food", null, null, true, 0, List.of(groceries));
		when(service.tree(null, null)).thenReturn(List.of(food));

		mockMvc.perform(get("/api/v1/categories"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(1))
				.andExpect(jsonPath("$[0].parentId").isEmpty())
				.andExpect(jsonPath("$[0].children[0].name").value("Groceries"))
				.andExpect(jsonPath("$[0].children[0].parentId").value(1))
				.andExpect(jsonPath("$[0].children[0].children").isEmpty());
	}

	@Test
	void treePassesActiveAndNameFilters() throws Exception {
		when(service.tree(true, "room")).thenReturn(List.of());

		mockMvc.perform(get("/api/v1/categories").param("active", "true").param("name", "room"))
				.andExpect(status().isOk());

		verify(service).tree(true, "room");
	}

	@Test
	void getReturnsCategory() throws Exception {
		when(service.get(2L)).thenReturn(RESPONSE);

		mockMvc.perform(get("/api/v1/categories/2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Groceries"))
				.andExpect(jsonPath("$.description").value("Weekly shopping"))
				.andExpect(jsonPath("$.parentId").value(1))
				.andExpect(jsonPath("$.active").value(true))
				.andExpect(jsonPath("$.version").value(0));
	}

	@Test
	void getUnknownCategoryReturns404ProblemDetail() throws Exception {
		when(service.get(9L)).thenThrow(new ResourceNotFoundException("Category", 9L));

		mockMvc.perform(get("/api/v1/categories/9"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("category.notFound"))
				.andExpect(jsonPath("$.args.id").value(9));
	}

	@Test
	void createReturns201() throws Exception {
		CategoryCreateRequest request = new CategoryCreateRequest("Groceries", "Weekly shopping", 1L);
		when(service.create(request)).thenReturn(RESPONSE);

		mockMvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Groceries", "description": "Weekly shopping", "parentId": 1}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(2));
	}

	@Test
	void createWithInvalidBodyReturns400() throws Exception {
		mockMvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "", "description": "%s"}
						""".formatted("x".repeat(256))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("request.validation"))
				.andExpect(jsonPath("$.errors.name.code").value("NotBlank"))
				.andExpect(jsonPath("$.errors.description.code").value("Size"))
				.andExpect(jsonPath("$.errors.description.args.max").value(255));

		verify(service, never()).create(any());
	}

	@Test
	void createBreakingRuleReturns422() throws Exception {
		when(service.create(any())).thenThrow(new BusinessRuleException("category.parentInactive",
				"The parent category is closed: 1", Map.of("parentId", 1L)));

		mockMvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Groceries", "parentId": 1}
						"""))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("category.parentInactive"))
				.andExpect(jsonPath("$.args.parentId").value(1));
	}

	@Test
	void updateReturnsCategory() throws Exception {
		CategoryUpdateRequest request = new CategoryUpdateRequest("Groceries", null, null, 0L);
		when(service.update(2L, request)).thenReturn(RESPONSE);

		mockMvc.perform(put("/api/v1/categories/2").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Groceries", "parentId": null, "version": 0}
						"""))
				.andExpect(status().isOk());

		verify(service).update(2L, request);
	}

	@Test
	void updateWithoutVersionReturns400() throws Exception {
		mockMvc.perform(put("/api/v1/categories/2").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Groceries"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.version.code").value("NotNull"));

		verify(service, never()).update(eq(2L), any());
	}

	@Test
	void changeActiveReturnsCategory() throws Exception {
		CategoryActiveRequest request = new CategoryActiveRequest(false, 0L);
		when(service.changeActive(2L, request)).thenReturn(RESPONSE);

		mockMvc.perform(patch("/api/v1/categories/2/active").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"active": false, "version": 0}
						"""))
				.andExpect(status().isOk());

		verify(service).changeActive(2L, request);
	}

	@Test
	void changeActiveWithoutActiveReturns400() throws Exception {
		mockMvc.perform(patch("/api/v1/categories/2/active").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"version": 0}
						"""))
				.andExpect(status().isBadRequest());

		verify(service, never()).changeActive(eq(2L), any());
	}
}
