package com.shk.mybudget.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.response.ConfigurationResponse;
import com.shk.mybudget.entity.Configuration;

@Mapper
public interface ConfigurationMapper {

	ConfigurationResponse toResponse(Configuration configuration);

	/** User and the managed fields are set by the service or JPA. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "version", ignore = true)
	Configuration toEntity(ConfigurationCreateRequest request);
}
