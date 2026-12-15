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
package com.ctrip.framework.apollo.portal.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Exchanges Portal handoffs and resolves the current permissions of Hub sessions. */
@Component
public class HubSessionClient {
  private final ObjectMapper mapper;
  private final String instanceId;
  private final String serviceKey;
  private final String apiUrl;
  public HubSessionClient(ObjectMapper mapper,
      @Value("${apollo.hub.instance-id:}") String instanceId,
      @Value("${apollo.hub.service-key:}") String serviceKey,
      @Value("${apollo.hub.api-url:}") String apiUrl) {
    this.mapper = mapper;
    this.instanceId = instanceId;
    this.serviceKey = serviceKey;
    this.apiUrl = apiUrl.replaceAll("/+$", "");
  }

  public JsonNode redeem(String ticket, String state) {
    Map<String, String> payload = new HashMap<>();
    payload.put("ticket", ticket);
    payload.put("state", state);
    return post("login-tickets/redeem", payload);
  }

  public JsonNode access(String session) {
    return post("access", Collections.singletonMap("session", session));
  }

  public JsonNode releaseOperators(List<Integer> userIds) {
    return post("release-operators", Collections.singletonMap("user_ids", userIds));
  }

  public void revoke(String session) {
    post("sessions/revoke", Collections.singletonMap("session", session));
  }

  private JsonNode post(String path, Map<String, ?> payload) {
    if (!instanceId.matches("[a-z0-9][a-z0-9-]{0,47}") || serviceKey.length() < 32) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
    HttpURLConnection connection = null;
    try {
      URI uri = URI.create(apiUrl + "/internal/apollo/instances/" + instanceId + "/" + path);
      if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
          || uri.getQuery() != null || uri.getFragment() != null) {
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
      }
      connection = (HttpURLConnection) uri.toURL().openConnection();
      connection.setInstanceFollowRedirects(false);
      connection.setConnectTimeout(3000);
      connection.setReadTimeout(5000);
      connection.setRequestMethod("POST");
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("X-Apollo-Hub-Key", serviceKey);
      connection.setDoOutput(true);
      byte[] request = mapper.writeValueAsBytes(payload);
      connection.setFixedLengthStreamingMode(request.length);
      try (OutputStream output = connection.getOutputStream()) {
        output.write(request);
      }
      int status = connection.getResponseCode();
      if (status == 401 || status == 403 || status == 404) {
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
      }
      if (status == 204) {
        return mapper.nullNode();
      }
      if (status != 200) {
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
      }
      try (InputStream input = connection.getInputStream();
          ByteArrayOutputStream output = new ByteArrayOutputStream()) {
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
          if (output.size() + count > 2_000_000) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
          }
          output.write(buffer, 0, count);
        }
        JsonNode body = mapper.readTree(output.toByteArray());
        if (body == null || !body.isObject()) {
          throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        return body;
      }
    } catch (IOException | IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    } finally {
      if (connection != null) {
        connection.disconnect();
      }
    }
  }
}
