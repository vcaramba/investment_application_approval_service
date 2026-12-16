package com.investment.approval.controller;

import com.investment.approval.dto.CategoryResponse;
import com.investment.approval.dto.CostCenterResponse;
import com.investment.approval.service.ReferenceDataService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/categories")
public class ReferenceDataController {

    private final ReferenceDataService referenceDataService;

    public ReferenceDataController(ReferenceDataService referenceDataService) {
        this.referenceDataService = referenceDataService;
    }

    @GetMapping
    public List<CategoryResponse> getCategories() {
        return referenceDataService.getCategories();
    }

    @GetMapping("/{id}/cost-centers")
    public List<CostCenterResponse> getCostCenters(@PathVariable("id") Long categoryId) {
        return referenceDataService.getCostCenters(categoryId);
    }
}
