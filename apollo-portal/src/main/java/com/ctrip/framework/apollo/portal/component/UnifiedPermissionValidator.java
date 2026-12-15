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

import com.ctrip.framework.apollo.common.entity.AppNamespace;
import com.ctrip.framework.apollo.openapi.auth.ConsumerPermissionValidator;
import com.ctrip.framework.apollo.portal.constant.UserIdentityConstants;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component("unifiedPermissionValidator")
public class UnifiedPermissionValidator implements PermissionValidator {

  private final UserPermissionValidator userPermissionValidator;
  private final UserTokenPermissionValidator userTokenPermissionValidator;
  private final ConsumerPermissionValidator consumerPermissionValidator;

  public UnifiedPermissionValidator(UserPermissionValidator userPermissionValidator,
      UserTokenPermissionValidator userTokenPermissionValidator,
      ConsumerPermissionValidator consumerPermissionValidator) {
    this.userPermissionValidator = userPermissionValidator;
    this.userTokenPermissionValidator = userTokenPermissionValidator;
    this.consumerPermissionValidator = consumerPermissionValidator;
  }

  private PermissionValidator getDelegate() {
    String type = UserIdentityContextHolder.getAuthType();
    if (UserIdentityConstants.USER.equals(type)) {
      return userPermissionValidator;
    }
    if (UserIdentityConstants.USER_TOKEN.equals(type)) {
      return userTokenPermissionValidator;
    }
    if (UserIdentityConstants.CONSUMER.equals(type)) {
      return consumerPermissionValidator;
    }
    throw new IllegalStateException("Unknown authentication type: " + type);
  }

  @Override
  public boolean hasModifyNamespacePermission(String appId, String env, String clusterName,
      String namespaceName) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.allows(appId, env, "edit");
    }
    return getDelegate().hasModifyNamespacePermission(appId, env, clusterName, namespaceName);
  }

  @Override
  public boolean hasReleaseNamespacePermission(String appId, String env, String clusterName,
      String namespaceName) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.allows(appId, env, "publish");
    }
    return getDelegate().hasReleaseNamespacePermission(appId, env, clusterName, namespaceName);
  }

  @Override
  public boolean hasAssignRolePermission(String appId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasAssignRolePermission(appId);
  }

  public boolean hasAssignRolePermission(String appId, String env, String clusterName,
      String namespaceName) {
    if (UserIdentityConstants.USER_TOKEN.equals(UserIdentityContextHolder.getAuthType())) {
      return userTokenPermissionValidator.hasAssignRolePermission(appId, env, clusterName,
          namespaceName);
    }
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasAssignRolePermission(appId);
  }

  @Override
  public boolean hasCreateNamespacePermission(String appId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateNamespacePermission(appId);
  }

  public boolean hasCreateNamespacePermission(String appId, String env, String clusterName,
      String namespaceName) {
    if (UserIdentityConstants.USER_TOKEN.equals(UserIdentityContextHolder.getAuthType())) {
      return userTokenPermissionValidator.hasCreateNamespacePermission(appId, env, clusterName,
          namespaceName);
    }
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateNamespacePermission(appId);
  }

  @Override
  public boolean hasCreateAppNamespacePermission(String appId, AppNamespace appNamespace) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateAppNamespacePermission(appId, appNamespace);
  }

  @Override
  public boolean hasCreateClusterPermission(String appId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateClusterPermission(appId);
  }

  public boolean hasCreateClusterPermission(String appId, String env, String clusterName) {
    if (UserIdentityConstants.USER_TOKEN.equals(UserIdentityContextHolder.getAuthType())) {
      return userTokenPermissionValidator.hasCreateClusterPermission(appId, env, clusterName);
    }
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateClusterPermission(appId);
  }

  @Override
  public boolean isSuperAdmin() {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().isSuperAdmin();
  }

  public boolean canExportAppConfig(String appId, String env) {
    return HubRequestAccess.isManaged() ? HubRequestAccess.allows(appId, env, "view")
        : isAppAdmin(appId);
  }

  @Override
  public boolean hasReadApplicationPermission(String appId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.allowsAnyEnvironment(appId);
    }
    return getDelegate().hasReadApplicationPermission(appId);
  }

  @Override
  public boolean shouldHideConfigToCurrentUser(String appId, String env, String clusterName,
      String namespaceName) {
    if (HubRequestAccess.isManaged()) {
      return !HubRequestAccess.allows(appId, env, "view");
    }
    return getDelegate().shouldHideConfigToCurrentUser(appId, env, clusterName, namespaceName);
  }

  @Override
  public boolean hasCreateApplicationPermission() {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateApplicationPermission();
  }

  @Override
  public boolean hasCreateApplicationPermission(String userId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasCreateApplicationPermission(userId);
  }

  @Override
  public boolean hasManageUsersPermission() {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasManageUsersPermission();
  }

  @Override
  public boolean hasDeleteNamespacePermission(String appId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasDeleteNamespacePermission(appId);
  }

  public boolean hasDeleteNamespacePermission(String appId, String env, String clusterName,
      String namespaceName) {
    if (UserIdentityConstants.USER_TOKEN.equals(UserIdentityContextHolder.getAuthType())) {
      return userTokenPermissionValidator.hasDeleteNamespacePermission(appId, env, clusterName,
          namespaceName);
    }
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasDeleteNamespacePermission(appId);
  }

  public boolean hasAnyUserTokenOperation(Collection<String> operations) {
    if (UserIdentityConstants.USER_TOKEN.equals(UserIdentityContextHolder.getAuthType())) {
      return userTokenPermissionValidator.hasAnyOperation(operations);
    }
    return true;
  }

  @Override
  public boolean hasManageAppMasterPermission(String appId) {
    if (HubRequestAccess.isManaged()) {
      return HubRequestAccess.isSystemAdmin();
    }
    return getDelegate().hasManageAppMasterPermission(appId);
  }
}
