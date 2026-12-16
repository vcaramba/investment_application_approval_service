package com.investment.approval.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.investment.approval.dto.CategoryResponse;
import com.investment.approval.dto.CostCenterResponse;
import com.investment.approval.service.ReferenceDataService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Reference data")
@RestController
@RequestMapping("/api/v1/categories")
public class ReferenceDataController {

    private final ReferenceDataService referenceDataService;

    public ReferenceDataController(ReferenceDataService referenceDataService) {
        this.referenceDataService = referenceDataService;
    }

    @Operation(summary = "List investment categories")
    @ApiResponse(responseCode = "200", description = "Categories", useReturnTypeSchema = true)
    @GetMapping
    public List<CategoryResponse> getCategories() {
        return referenceDataService.getCategories();
    }

    @Operation(summary = "List cost centers belonging to a category")
    @ApiResponse(responseCode = "200", description = "Cost centers", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Category not found", content = @Content)
    @GetMapping("/{id}/cost-centers")
    public List<CostCenterResponse> getCostCenters(@PathVariable("id") Long categoryId) {
        return referenceDataService.getCostCenters(categoryId);
    }
}
