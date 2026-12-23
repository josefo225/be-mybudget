package com.shk.mybudget.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.shk.mybudget.dto.response.ExpensesByCategoryResponse;
import com.shk.mybudget.service.ReportService;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	/** What was spent in each category between two dates, in one account or in all the open ones. */
	@GetMapping("/expenses-by-category")
	ExpensesByCategoryResponse expensesByCategory(
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
			@RequestParam(required = false) Long accountId,
			@RequestParam(defaultValue = "false") boolean includeProjected,
			@RequestParam(defaultValue = "false") boolean includeInactive) {
		return reportService.expensesByCategory(dateFrom, dateTo, accountId, includeProjected, includeInactive);
	}
}
