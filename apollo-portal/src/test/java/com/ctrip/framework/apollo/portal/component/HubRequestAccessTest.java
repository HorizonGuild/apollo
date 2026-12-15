/*
 * Copyright 2025 Apollo Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
package com.ctrip.framework.apollo.portal.component;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ctrip.framework.apollo.portal.api.HubSessionClient;
import com.ctrip.framework.apollo.portal.controller.HubLoginController;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.mvc.ParameterizableViewController;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

class HubRequestAccessTest {

  @Test
  void permitsReadNavigationToApplicationPages() {
    ResourceHttpRequestHandler resources = new ResourceHttpRequestHandler();
    assertTrue(HubRequestAccess.isApplicationPageNavigation("/", true,
        new ParameterizableViewController()));
    for (String path : new String[]{"/index.html", "/config.html", "/config/history.html",
        "/config/diff.html", "/config/sync.html", "/config_export.html", "/user-manage.html"}) {
      assertTrue(HubRequestAccess.isApplicationPageNavigation(path, true, resources), path);
      assertFalse(HubRequestAccess.isApplicationPageNavigation(path, false, resources), path);
    }
  }

  @Test
  void rendersAnErrorDispatchWithoutLookingUpHubPermissionsAgain() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
    request.setDispatcherType(DispatcherType.ERROR);
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("hub:test", null,
            AuthorityUtils.createAuthorityList(HubLoginController.HUB_AUTHORITY)));
    try {
      assertTrue(new HubRequestAccess(null, null)
          .preHandle(request, new MockHttpServletResponse(), new Object()));
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  @Test
  void permitsHubExportOnlyForAppAndEnvironmentWithViewGrant() throws Exception {
    HubSessionClient hub = mock(HubSessionClient.class);
    HubLoginController login = mock(HubLoginController.class);
    when(login.isEnabled()).thenReturn(true);
    when(hub.access("session")).thenReturn(new ObjectMapper().readTree("""
        {"applications": [
          {"environment": "DEV", "app_id": "nise*", "operations": ["view"]},
          {"environment": "FAT", "app_id": "nise*", "operations": ["publish"]}
        ]}
        """));
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/config_export.html");
    request.getSession().setAttribute(HubLoginController.HUB_SESSION, "session");
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("hub:test", null,
            AuthorityUtils.createAuthorityList(HubLoginController.HUB_AUTHORITY)));
    try {
      assertTrue(new HubRequestAccess(hub, login).preHandle(request, new MockHttpServletResponse(),
          new ResourceHttpRequestHandler()));
      var validator = new UnifiedPermissionValidator(null, null, null);
      assertTrue(validator.canExportAppConfig("nise-auth", "DEV"));
      assertFalse(validator.canExportAppConfig("nise-auth", "FAT"));
      assertFalse(validator.canExportAppConfig("outside-grant", "DEV"));
    } finally {
      RequestContextHolder.resetRequestAttributes();
      SecurityContextHolder.clearContext();
    }
  }

  @Test
  void doesNotPermitAdminPagesOrApplicationApisAsPageNavigation() {
    ResourceHttpRequestHandler resources = new ResourceHttpRequestHandler();
    assertFalse(HubRequestAccess.isApplicationPageNavigation("/system-role-manage.html", true,
        resources));
    assertFalse(HubRequestAccess.isApplicationPageNavigation("/openapi/v1/apps", true, resources));
    assertFalse(HubRequestAccess.isApplicationPageNavigation("/config/history.html", true,
        new ParameterizableViewController()));
  }
}
