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

import com.ctrip.framework.apollo.portal.controller.HubLoginController;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.mvc.ParameterizableViewController;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

class HubRequestAccessTest {

  @Test
  void permitsReadNavigationToApplicationPages() {
    ResourceHttpRequestHandler resources = new ResourceHttpRequestHandler();
    assertTrue(HubRequestAccess.isApplicationPageNavigation("/", true,
        new ParameterizableViewController()));
    for (String path : new String[]{"/index.html", "/config.html", "/config/history.html",
        "/config/diff.html", "/config/sync.html"}) {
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
  void doesNotPermitAdminPagesOrApplicationApisAsPageNavigation() {
    ResourceHttpRequestHandler resources = new ResourceHttpRequestHandler();
    assertFalse(HubRequestAccess.isApplicationPageNavigation("/user-manage.html", true, resources));
    assertFalse(HubRequestAccess.isApplicationPageNavigation("/openapi/v1/apps", true, resources));
    assertFalse(HubRequestAccess.isApplicationPageNavigation("/config/history.html", true,
        new ParameterizableViewController()));
  }
}
