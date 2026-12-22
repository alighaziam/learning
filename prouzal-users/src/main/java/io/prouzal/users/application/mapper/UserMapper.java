package io.prouzal.users.application.mapper;

import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.infrastructure.persistence.entity.UserEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "status", expression = "java(user.getStatus().name())")
    UserProfileResponse toResponse(UserEntity user);
}
