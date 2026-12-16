package com.investment.approval.service;

import com.investment.approval.dto.CategoryResponse;
import com.investment.approval.dto.CostCenterResponse;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.repository.CategoryRepository;
import com.investment.approval.repository.CostCenterRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReferenceDataService {

    private final CategoryRepository categoryRepository;
    private final CostCenterRepository costCenterRepository;

    public ReferenceDataService(
            CategoryRepository categoryRepository,
            CostCenterRepository costCenterRepository) {
        this.categoryRepository = categoryRepository;
        this.costCenterRepository = costCenterRepository;
    }

    public List<CategoryResponse> getCategories() {
        return categoryRepository.findAll(Sort.by("name").ascending())
            .stream()
            .map(category -> new CategoryResponse(category.getId(), category.getName()))
            .toList();
    }

    public List<CostCenterResponse> getCostCenters(Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new ResourceNotFoundException("Category not found: " + categoryId);
        }

        return costCenterRepository.findAllByCategory_IdOrderByNameAsc(categoryId)
            .stream()
            .map(center -> new CostCenterResponse(center.getId(), center.getName(), categoryId))
            .toList();
    }
}
