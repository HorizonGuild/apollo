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

import com.ctrip.framework.apollo.portal.api.HubSessionClient;
import com.ctrip.framework.apollo.portal.controller.HubLoginController;
import com.ctrip.framework.apollo.portal.environment.Env;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.Set;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

/** Checks Hub-managed sessions and applies their current Portal permissions. */
@Configuration
@Profile("auth")
public class HubRequestAccess implements WebMvcConfigurer, HandlerInterceptor {
  private static final String ACCESS = HubRequestAccess.class.getName() + ".access";
  private static final Set<String> APPLICATION_PAGES = Set.of(
      "/index.html", "/config.html", "/config/history.html", "/config/diff.html",
      "/config/sync.html", "/config_export.html", "/user-manage.html");
  private final HubSessionClient hub;
  private final HubLoginController login;

  public HubRequestAccess(HubSessionClient hub, HubLoginController login) {
    this.hub = hub;
    this.login = login;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this).excludePathPatterns("/auth/hub/**", "/scripts/**", "/styles/**",
        "/vendor/**", "/views/**", "/img/**", "/i18n/**", "/prefix-path", "/health");
  }

  public static boolean isManaged() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null && authentication.getAuthorities().stream()
        .anyMatch(authority -> HubLoginController.HUB_AUTHORITY.equals(authority.getAuthority()));
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (request.getDispatcherType() == DispatcherType.ERROR || !isManaged()) {
      return true;
    }
    HttpSession session = request.getSession(false);
    Object reference = session == null ? null : session.getAttribute(HubLoginController.HUB_SESSION);
    if (!(reference instanceof String) || !login.isEnabled()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    String path = request.getRequestURI().substring(request.getContextPath().length());
    if (path.startsWith("/openapi/")
        && (!path.startsWith("/openapi/v1/") || request.getHeader("Authorization") != null)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    String method = request.getMethod();
    boolean read = RequestMethod.GET.name().equals(method) || RequestMethod.HEAD.name().equals(method);
    if (!read && !login.isExpectedOrigin(request.getHeader("Origin"))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    JsonNode access = hub.access((String) reference);
    if (!access.path("applications").isArray()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
    request.setAttribute(ACCESS, access);
    if (isSystemAdmin()) {
      return true;
    }
    if (!(handler instanceof HandlerMethod)) {
      if (isApplicationPageNavigation(path, read, handler)) {
        return true;
      }
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    HubAllowed allowed = ((HandlerMethod) handler).getMethodAnnotation(HubAllowed.class);
    if (allowed == null) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    @SuppressWarnings("unchecked")
    Map<String, String> variables = (Map<String, String>) request.getAttribute(
        HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
    String appId = variables == null ? null : variables.get("appId");
    String env = variables == null ? null : variables.get("env");
    if (appId != null && (env == null ? !allowsAnyEnvironment(appId)
        : !allows(appId, env, allowed.value()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    return true;
  }

  static boolean isApplicationPageNavigation(String path, boolean read, Object handler) {
    // The welcome page may be handled by a view controller. Application data still uses
    // the permission-checked APIs.
    return read && ("/".equals(path)
        || (handler instanceof ResourceHttpRequestHandler && APPLICATION_PAGES.contains(path)));
  }

  public static boolean allowsAnyEnvironment(String appId) {
    return allows(appId, null, "view");
  }

  public static JsonNode currentAccess() {
    if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes) {
      HttpServletRequest request =
          ((ServletRequestAttributes) RequestContextHolder.getRequestAttributes()).getRequest();
      Object context = request.getAttribute(ACCESS);
      if (context instanceof JsonNode) {
        return (JsonNode) context;
      }
    }
    return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
  }

  public static boolean isSystemAdmin() {
    return isManaged() && currentAccess().path("is_system_admin").asBoolean(false);
  }

  public static boolean allows(String appId, String env, String operation) {
    if (isSystemAdmin()) {
      return true;
    }
    String environment = env == null ? null : Env.valueOf(env).getName();
    for (JsonNode app : currentAccess().path("applications")) {
      if (matches(appId, app.path("app_id").asText())
          && (environment == null || matches(environment, app.path("environment").asText()))) {
        for (JsonNode grant : app.path("operations")) {
          if (operation.equals(grant.asText())) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private static boolean matches(String value, String pattern) {
    int valueIndex = 0;
    int patternIndex = 0;
    int lastWildcard = -1;
    int wildcardMatch = 0;
    while (valueIndex < value.length()) {
      if (patternIndex < pattern.length() && pattern.charAt(patternIndex) == value.charAt(valueIndex)) {
        patternIndex++;
        valueIndex++;
      } else if (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
        lastWildcard = patternIndex++;
        wildcardMatch = valueIndex;
      } else if (lastWildcard >= 0) {
        patternIndex = lastWildcard + 1;
        valueIndex = ++wildcardMatch;
      } else {
        return false;
      }
    }
    while (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
      patternIndex++;
    }
    return patternIndex == pattern.length();
  }
}
