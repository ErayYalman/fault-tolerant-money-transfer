package com.fintech.transfer.presentation.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

import com.fintech.transfer.domain.model.TransferDailySummary;
import com.fintech.transfer.presentation.dto.Response.TransferDailySummaryResponse;

@Mapper(componentModel = "spring")
public interface TransferDashboardMapper {

    TransferDashboardMapper INSTANCE = Mappers.getMapper(TransferDashboardMapper.class);

    @Mapping(target = "transferDate", source = "transferDate")
    @Mapping(target = "totalTransfers", source = "totalTransfers")
    @Mapping(target = "completedTransfers", source = "completedTransfers")
    @Mapping(target = "unsuccessfulTransfers", source = "unsuccessfulTransfers")
    @Mapping(target = "inProgressTransfers", source = "inProgressTransfers")
    TransferDailySummaryResponse toResponse(TransferDailySummary summary);
}
