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
package com.ctrip.framework.apollo.portal.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ctrip.framework.apollo.portal.api.HubSessionClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

class HubLoginControllerTest {
  private static final String ORIGIN = "https://portal.example.test";
  private static final String TICKET = "abcdefghijklmnopqrstuvwxyz0123456789ABCDE";
  private final HubSessionClient hub = mock(HubSessionClient.class);
  private final HubLoginController controller =
      new HubLoginController(hub, "dev", "https://hub.example.test", ORIGIN, true);

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void rejectsCallbacksWithoutExpectedOriginAndSession() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    assertThrows(ResponseStatusException.class, () -> controller.callback(request, ORIGIN, TICKET));
    controller.start(request);
    assertThrows(ResponseStatusException.class,
        () -> controller.callback(request, "https://other.example.test", TICKET));
    verifyNoInteractions(hub);
  }

  @Test
  void createsRestrictedPrincipalAndConsumesBrowserState() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    controller.start(request);
    when(hub.redeem(eq(TICKET), anyString())).thenReturn(new ObjectMapper().readTree(
        "{\"user_id\":23,\"session\":\"abcdefghijklmnopqrstuvwxyz0123456789ABCDE\"}"));

    controller.callback(request, ORIGIN, TICKET);

    assertEquals("hub:23", SecurityContextHolder.getContext().getAuthentication().getName());
    assertEquals(Collections.singletonList(new SimpleGrantedAuthority(HubLoginController.HUB_AUTHORITY)),
        SecurityContextHolder.getContext().getAuthentication().getAuthorities());
    assertThrows(ResponseStatusException.class, () -> controller.callback(request, ORIGIN, TICKET));
  }
}
