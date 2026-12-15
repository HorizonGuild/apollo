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
import java.util.Map;
import com.ctrip.framework.apollo.common.constants.ReleaseOperationContext;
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
    List<ReleaseHistoryDTO> rows = List.of(history("hub:3", "hub:4"),
        history("local-admin", "local-editor"), history("hub:5", null));
    when(historyApi.findReleaseHistoriesByNamespace("app", Env.DEV, "default", "application", 0, 7))
        .thenReturn(new PageDTO<>(rows, PageRequest.of(0, 7), rows.size()));
    when(releases.findReleaseByIds(Env.DEV, Set.of())).thenReturn(List.of());
    when(hub.releaseOperators(ArgumentMatchers.argThat(ids -> Set.copyOf(ids).equals(Set.of(3, 4, 5)))))
        .thenReturn(new ObjectMapper().readTree("{\"3\":\"sso-publisher\",\"4\":\"sso-editor\"}"));

    var result = new ReleaseHistoryService(historyApi, releases, hub, enricher)
        .findNamespaceReleaseHistory("app", Env.DEV, "default", "application", 0, 7);

    assertEquals("sso-publisher", result.get(0).getOperator());
    assertEquals("sso-editor", result.get(0).getEditor());
    assertEquals("local-admin", result.get(1).getOperator());
    assertEquals("local-editor", result.get(1).getEditor());
    assertNull(result.get(2).getOperator());
    assertNull(result.get(2).getEditor());
  }

  private ReleaseHistoryDTO history(String operator, String editor) {
    var history = new ReleaseHistoryDTO();
    history.setDataChangeCreatedBy(operator);
    if (editor != null) {
      history.setOperationContext(Map.of(ReleaseOperationContext.CONFIG_EDITOR, editor));
    }
    history.setDataChangeLastModifiedTime(new Date(1700000000000L));
    return history;
  }
}
