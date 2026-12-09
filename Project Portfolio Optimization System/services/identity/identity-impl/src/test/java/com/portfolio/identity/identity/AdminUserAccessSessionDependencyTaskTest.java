package com.portfolio.identity.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.identity.auth.AccessSessionService;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class AdminUserAccessSessionDependencyTaskTest {

    @Test
    void adminUserServiceMustDependOnAccessSessionServiceForRevocation() {
        boolean hasAccessSessionsField = Arrays.stream(AdminUserService.class.getDeclaredFields())
                .map(Field::getType)
                .anyMatch(type -> type.equals(AccessSessionService.class));
        boolean hasAccessSessionsCtor = Arrays.stream(AdminUserService.class.getDeclaredConstructors())
                .map(Constructor::getParameterTypes)
                .flatMap(Arrays::stream)
                .anyMatch(type -> type.equals(AccessSessionService.class));

        assertThat(hasAccessSessionsField || hasAccessSessionsCtor)
                .as("AdminUserService must revoke Redis access sessions on block/role change")
                .isTrue();
    }
}
