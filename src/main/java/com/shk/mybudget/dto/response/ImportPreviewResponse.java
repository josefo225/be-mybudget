package com.shk.mybudget.dto.response;

import java.util.List;

/** What a file would import. Nothing is saved yet. The rows keep the file's order. */
public record ImportPreviewResponse(List<ImportRowResponse> rows) {
}
