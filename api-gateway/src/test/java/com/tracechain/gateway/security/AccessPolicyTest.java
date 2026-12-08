package com.tracechain.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.gateway.security.AccessPolicy.Access;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;

class AccessPolicyTest {

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({
            "POST,   /auth/token,                          PUBLIC",
            "GET,    /auth/token,                          DENY",
            "GET,    /public/passport/LOT-2026-001,        PUBLIC",
            "POST,   /public/passport/LOT-2026-001,        DENY",
            "GET,    /api/v1/public/passport/LOT-2026-001, PUBLIC",
            "GET,    /swagger-ui.html,                     PUBLIC",
            "GET,    /swagger-ui/index.html,               PUBLIC",
            "GET,    /v3/api-docs,                         PUBLIC",
            "GET,    /v3/api-docs/swagger-config,          PUBLIC",
            "POST,   /v3/api-docs,                         DENY",
            "GET,    /v3/api-docsx,                        DENY",
            "GET,    /actuator/health,                     PUBLIC",
            "GET,    /actuator/health/readiness,           PUBLIC",
            "GET,    /actuator/info,                       PUBLIC",
            "GET,    /actuator/prometheus,                 READ",
            "GET,    /actuator/env,                        DENY",
            "GET,    /api/v1/products,                     READ",
            "GET,    /api/v1/lots/4/timeline,              READ",
            "GET,    /api/v1/lots/4/integrity,             READ",
            "POST,   /api/v1/products,                     WRITE",
            "PUT,    /api/v1/products/1,                   WRITE",
            "DELETE, /api/v1/products/1,                   WRITE",
            "POST,   /api/v1/lots/4/operations,            WRITE",
            "POST,   /api/v1/lots/4/recall,                WRITE",
            "OPTIONS,/api/v1/products,                     PUBLIC",
            "GET,    /admin,                               DENY",
            "GET,    /api/v2/products,                     DENY"
    })
    void requiredAccessByMethodAndPath(String method, String path, Access expected) {
        assertThat(AccessPolicy.requiredAccess(HttpMethod.valueOf(method), path)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} autorise {1} : {2}")
    @CsvSource({
            "READ,  MANUFACTURER, true",
            "READ,  AUDITOR,      true",
            "WRITE, MANUFACTURER, true",
            "WRITE, AUDITOR,      false",
            "DENY,  MANUFACTURER, false",
            "DENY,  AUDITOR,      false"
    })
    void rolesGrantedByEachAccessLevel(Access access, Role role, boolean granted) {
        assertThat(access.allows(role)).isEqualTo(granted);
    }
}
