package com.shk.mybudget.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.shk.mybudget.dto.response.ImportMatchResponse;
import com.shk.mybudget.dto.response.ImportRowResponse;
import com.shk.mybudget.dto.response.ImportRowStatus;
import com.shk.mybudget.entity.Category;
import com.shk.mybudget.entity.Transaction;
import com.shk.mybudget.service.StatementRow;

@Mapper
public interface ImportMapper {

	ImportMatchResponse toMatch(Transaction transaction);

	@Mapping(target = "category", source = "category")
	@Mapping(target = "description", source = "row.description")
	ImportRowResponse toRow(StatementRow row, Category category, ImportRowStatus status, Long transactionId,
			List<ImportMatchResponse> matches);
}
