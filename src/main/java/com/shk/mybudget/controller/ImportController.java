package com.shk.mybudget.controller;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.shk.mybudget.dto.request.ImportFormat;
import com.shk.mybudget.dto.request.ImportRequest;
import com.shk.mybudget.dto.response.ImportPreviewResponse;
import com.shk.mybudget.dto.response.ImportResponse;
import com.shk.mybudget.service.ImportService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/accounts/{accountId}/imports")
public class ImportController {

	private final ImportService importService;

	public ImportController(ImportService importService) {
		this.importService = importService;
	}

	/** Reads the file and suggests what to do with each row. Saves nothing. */
	@PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ImportPreviewResponse preview(@PathVariable Long accountId, @RequestParam ImportFormat format,
			@RequestPart MultipartFile file) throws IOException {
		return importService.preview(accountId, format, file.getBytes());
	}

	/** Saves the rows the user confirmed. */
	@PostMapping
	ImportResponse create(@PathVariable Long accountId, @Valid @RequestBody ImportRequest request) {
		return importService.create(accountId, request);
	}
}
