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
package com.ctrip.framework.apollo.portal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ctrip.framework.apollo.common.dto.PageDTO;
import com.ctrip.framework.apollo.common.dto.ReleaseHistoryDTO;
import com.ctrip.framework.apollo.portal.api.AdminServiceAPI.ReleaseHistoryAPI;
import com.ctrip.framework.apollo.portal.api.HubSessionClient;
import com.ctrip.framework.apollo.portal.environment.Env;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.domain.PageRequest;

/** Verifies historical Hub operators are resolved without changing local usernames. */
class ReleaseHistoryServiceTest {

  @Test
  void displaysResolvedHubUsernamesAndPreservesLocalOperators() throws Exception {
    ReleaseHistoryAPI historyApi = mock(ReleaseHistoryAPI.class);
    ReleaseService releases = mock(ReleaseService.class);
    var hub = mock(HubSessionClient.class);
    var enricher = mock(AdditionalUserInfoEnrichService.class);
    List<ReleaseHistoryDTO> rows = List.of(history("hub:3"), history("local-admin"), history("hub:4"));
    when(historyApi.findReleaseHistoriesByNamespace("app", Env.DEV, "default", "application", 0, 7))
        .thenReturn(new PageDTO<>(rows, PageRequest.of(0, 7), rows.size()));
    when(releases.findReleaseByIds(Env.DEV, Set.of())).thenReturn(List.of());
    when(hub.releaseOperators(ArgumentMatchers.argThat(ids -> Set.copyOf(ids).equals(Set.of(3, 4)))))
        .thenReturn(new ObjectMapper().readTree("{\"3\":\"sso-developer\"}"));

    var result = new ReleaseHistoryService(historyApi, releases, hub, enricher)
        .findNamespaceReleaseHistory("app", Env.DEV, "default", "application", 0, 7);

    assertEquals("sso-developer", result.get(0).getOperator());
    assertEquals("local-admin", result.get(1).getOperator());
    assertNull(result.get(2).getOperator());
  }

  private ReleaseHistoryDTO history(String operator) {
    var history = new ReleaseHistoryDTO();
    history.setDataChangeCreatedBy(operator);
    history.setDataChangeLastModifiedTime(new Date(1700000000000L));
    return history;
  }
}
