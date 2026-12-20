package com.shk.mybudget.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import com.shk.mybudget.dto.request.ConfigurationCreateRequest;
import com.shk.mybudget.dto.request.ConfigurationUpdateRequest;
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

	/** The name is fixed; the request's version is only checked by the service, never copied. */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "name", ignore = true)
	@Mapping(target = "version", ignore = true)
	void update(ConfigurationUpdateRequest request, @MappingTarget Configuration configuration);
}
