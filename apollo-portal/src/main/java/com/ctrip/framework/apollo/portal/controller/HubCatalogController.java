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

import com.ctrip.framework.apollo.common.dto.AppDTO;
import com.ctrip.framework.apollo.portal.api.AdminServiceAPI.AppAPI;
import com.ctrip.framework.apollo.portal.component.PortalSettings;
import com.ctrip.framework.apollo.portal.environment.Env;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Serves complete application directory snapshots to the registered DevOps Hub instance. */
@RestController
public class HubCatalogController {
  private static final int PAGE_SIZE = 100;
  private static final int MAX_APPLICATIONS = 5000;

  private final PortalSettings settings;
  private final AppAPI appApi;
  private final String instanceId;
  private final String serviceKey;

  public HubCatalogController(PortalSettings settings, AppAPI appApi,
      @Value("${apollo.hub.instance-id:}") String instanceId,
      @Value("${apollo.hub.service-key:}") String serviceKey) {
    this.settings = settings;
    this.appApi = appApi;
    this.instanceId = instanceId;
    this.serviceKey = serviceKey;
  }

  @GetMapping("/internal/devops-hub/catalog")
  public Map<String, Object> catalog(
      @RequestHeader(value = "X-Apollo-Hub-Instance", defaultValue = "") String instance,
      @RequestHeader(value = "X-Apollo-Hub-Key", defaultValue = "") String key) {
    if (instanceId.isEmpty() || serviceKey.length() < 32) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    if (!instanceId.equals(instance) || !MessageDigest.isEqual(
        serviceKey.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }

    List<Env> environments = settings.getActiveEnvs();
    if (environments.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
    List<Map<String, String>> applications = new ArrayList<>();
    for (Env env : environments) {
      for (int page = 0; ; page++) {
        AppDTO[] entries = appApi.listApps(env, page, PAGE_SIZE);
        if (entries == null || entries.length > PAGE_SIZE
            || applications.size() + entries.length > MAX_APPLICATIONS) {
          throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        for (AppDTO app : entries) {
          Map<String, String> item = new LinkedHashMap<>();
          item.put("environment", env.getName());
          item.put("app_id", app.getAppId());
          item.put("name", app.getName());
          applications.add(item);
        }
        if (entries.length < PAGE_SIZE) {
          break;
        }
      }
    }

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("instance_id", instanceId);
    result.put("complete", true);
    result.put("applications", applications);
    return result;
  }
}
