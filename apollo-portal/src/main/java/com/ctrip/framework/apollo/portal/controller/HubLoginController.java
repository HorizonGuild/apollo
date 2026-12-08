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

import com.ctrip.framework.apollo.portal.api.HubSessionClient;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Creates browser-bound Hub handoffs and a Portal session with a distinct authority. */
@RestController
@Profile("auth")
public class HubLoginController {
  public static final String HUB_AUTHORITY = "ROLE_HUB_PORTAL";
  public static final String HUB_SESSION = HubLoginController.class.getName() + ".session";
  private static final String STATE = HubLoginController.class.getName() + ".state";
  private static final String STATE_EXPIRY = HubLoginController.class.getName() + ".stateExpiry";
  private static final SecureRandom RANDOM = new SecureRandom();

  private final HubSessionClient hub;
  private final String instanceId;
  private final String browserUrl;
  private final String publicOrigin;
  private final boolean enabled;

  public HubLoginController(HubSessionClient hub,
      @Value("${apollo.hub.instance-id:}") String instanceId,
      @Value("${apollo.hub.browser-url:}") String browserUrl,
      @Value("${apollo.hub.public-origin:}") String publicOrigin,
      @Value("${apollo.hub.login-enabled:false}") boolean enabled) {
    this.hub = hub;
    this.instanceId = instanceId;
    this.browserUrl = browserUrl.replaceAll("/+$", "");
    this.publicOrigin = publicOrigin;
    this.enabled = enabled;
  }

  @GetMapping("/auth/hub/available")
  public ResponseEntity<Void> available() {
    requireEnabled();
    return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
  }

  @GetMapping("/auth/hub/start")
  public ResponseEntity<Void> start(HttpServletRequest request) {
    requireEnabled();
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    HttpSession session = request.getSession();
    session.setAttribute(STATE, state);
    session.setAttribute(STATE_EXPIRY, Instant.now().plusSeconds(600).toEpochMilli());
    URI target = URI.create(browserUrl + "/apollo-launch?instance=" + instanceId + "&state=" + state);
    return ResponseEntity.status(HttpStatus.SEE_OTHER).location(target)
        .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer").build();
  }

  @GetMapping(value = "/auth/hub/callback", produces = MediaType.TEXT_HTML_VALUE)
  public ResponseEntity<String> callbackPage() {
    requireEnabled();
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .header("Referrer-Policy", "same-origin")
        .header("Content-Security-Policy", "default-src 'none'; script-src 'self'; "
            + "form-action 'self'; frame-ancestors 'none'; base-uri 'none'")
        .contentType(MediaType.TEXT_HTML)
        .body(callbackHtml());
  }

  private String callbackHtml() {
    try (java.io.InputStream stream = new ClassPathResource("hub-login-callback.html").getInputStream()) {
      return org.springframework.util.StreamUtils.copyToString(stream, java.nio.charset.StandardCharsets.UTF_8);
    } catch (java.io.IOException exception) {
      throw new IllegalStateException("Cannot load Hub callback page", exception);
    }
  }

  @PostMapping("/auth/hub/callback")
  public ResponseEntity<Void> callback(HttpServletRequest request,
      @RequestHeader(value = "Origin", defaultValue = "") String origin,
      @RequestParam("ticket") String ticket) {
    requireEnabled();
    HttpSession session = request.getSession(false);
    if (!publicOrigin.equals(origin) || session == null || !ticket.matches("[A-Za-z0-9_-]{40,96}")) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    String state = (String) session.getAttribute(STATE);
    Object stateExpiry = session.getAttribute(STATE_EXPIRY);
    session.removeAttribute(STATE);
    session.removeAttribute(STATE_EXPIRY);
    if (state == null || !(stateExpiry instanceof Number)
        || ((Number) stateExpiry).longValue() <= System.currentTimeMillis()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    JsonNode result = hub.redeem(ticket, state);
    long userId = result.path("user_id").asLong();
    String reference = result.path("session").asText();
    if (userId <= 0 || !reference.matches("[A-Za-z0-9_-]{40,96}")) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
    request.changeSessionId();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new UsernamePasswordAuthenticationToken("hub:" + userId, null,
        Collections.singletonList(new SimpleGrantedAuthority(HUB_AUTHORITY))));
    SecurityContextHolder.setContext(context);
    session.setAttribute(HUB_SESSION, reference);
    session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
    return ResponseEntity.status(HttpStatus.SEE_OTHER)
        .location(URI.create(request.getContextPath() + "/index.html"))
        .cacheControl(CacheControl.noStore()).build();
  }

  @GetMapping("/auth/hub/session")
  public ResponseEntity<JsonNode> session(HttpServletRequest request) {
    requireEnabled();
    HttpSession session = request.getSession(false);
    Object reference = session == null ? null : session.getAttribute(HUB_SESSION);
    if (!(reference instanceof String)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(hub.access((String) reference));
  }

  @PostMapping("/auth/hub/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request,
      @RequestHeader(value = "Origin", defaultValue = "") String origin) {
    requireEnabled();
    if (!publicOrigin.equals(origin)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    HttpSession session = request.getSession(false);
    Object reference = session == null ? null : session.getAttribute(HUB_SESSION);
    if (reference instanceof String) {
      try {
        hub.revoke((String) reference);
      } finally {
        session.invalidate();
        SecurityContextHolder.clearContext();
      }
    }
    return ResponseEntity.status(HttpStatus.SEE_OTHER)
        .location(URI.create(request.getContextPath() + "/signin"))
        .cacheControl(CacheControl.noStore()).build();
  }

  public boolean isExpectedOrigin(String origin) {
    return publicOrigin.equals(origin);
  }

  public boolean isEnabled() {
    return enabled && instanceId.matches("[a-z0-9][a-z0-9-]{0,47}")
        && isHttpsUrl(browserUrl) && isHttpsUrl(publicOrigin);
  }

  private void requireEnabled() {
    if (!isEnabled()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
  }

  private boolean isHttpsUrl(String value) {
    try {
      URI uri = URI.create(value);
      return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
          && uri.getQuery() == null && uri.getFragment() == null;
    } catch (IllegalArgumentException exception) {
      return false;
    }
  }
}
