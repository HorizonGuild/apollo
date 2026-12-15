/*
 * Copyright 2024 Apollo Authors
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
release_history_module.controller("ReleaseHistoryController",
    ['$scope', '$location', '$translate', 'AppUtil', 'EventManager',
        'ReleaseService', 'ConfigService', 'PermissionService', 'ReleaseHistoryService', releaseHistoryController
    ]);

function releaseHistoryController($scope, $location, $translate, AppUtil, EventManager,
    ReleaseService, ConfigService, PermissionService, ReleaseHistoryService) {

    var params = AppUtil.parseParams($location.$$url);
    $scope.pageContext = {
        appId: params.appid,
        env: params.env,
        clusterName: params.clusterName,
        namespaceName: params.namespaceName,
        releaseId: params.releaseId,
        releaseHistoryId: params.releaseHistoryId
    };
    var PAGE_SIZE = 7;
    var activeRange = {};
    var queryVersion = 0;
    var CONFIG_VIEW_TYPE = {
        DIFF: 'diff',
        ALL: 'all'
    };
    var selectedReleaseId = -1;

    $scope.namespace = {};
    $scope.historyPanel = {minWidth: 700};
    $scope.historyList = {width: 780, minWidth: 320};
    $scope.historyColumns = [
        {label: 'Config.History.Editor', width: 320, minWidth: 168},
        {label: 'Config.History.Publisher', width: 320, minWidth: 168},
        {label: 'Common.Operation', width: 138, minWidth: 92},
        {label: 'ApolloAuditLog.HappenedTime', width: 174, minWidth: 118}
    ];
    $scope.historyTableWidth = function () {
        return $scope.historyColumns.reduce(function (total, column) {
            return total + column.width;
        }, 0);
    };
    $scope.dateFilter = {};
    $scope.queryHistory = function () {
        activeRange = angular.copy($scope.dateFilter);
        queryVersion++;
        $scope.page = 0;
        $scope.releaseHistories = [];
        $scope.history = null;
        $scope.selectedReleaseHistory = 0;
        selectedReleaseId = -1;
        $scope.hasLoadAll = false;
        $scope.historyLoading = false;
        findReleaseHistory();
    };
    $scope.setRecentDateRange = function (days) {
        $scope.dateFilter = AppUtil.recentDateRange(days);
        $scope.queryHistory();
    };
    $scope.resetDateRange = function () {
        $scope.dateFilter = {};
        $scope.queryHistory();
    };
    $scope.page = 0;
    $scope.releaseHistories = [];
    $scope.hasLoadAll = false;
    $scope.selectedReleaseHistory = 0;
    $scope.isTextNamespace = false;
    // whether current user can view config
    $scope.isConfigHidden = false;

    $scope.showReleaseHistoryDetail = showReleaseHistoryDetail;
    $scope.selectHistoryWithKeyboard = function (event, history) {
        if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            showReleaseHistoryDetail(history);
        }
    };
    $scope.rollback = rollback;
    $scope.preRollback = preRollback;
    $scope.switchConfigViewType = switchConfigViewType;
    $scope.findReleaseHistory = findReleaseHistory;
    $scope.showText = showText;
    $scope.showTextDiff = showTextDiff;

    EventManager.subscribe(EventManager.EventType.REFRESH_RELEASE_HISTORY, function () {
        location.reload(true);
    });

    init();

    function init() {

        findReleaseHistory();

        loadNamespace();
    }

    function preRollback() {
        EventManager.emit(EventManager.EventType.PRE_ROLLBACK_NAMESPACE, { namespace: $scope.namespace, toReleaseId: selectedReleaseId });
    }

    function rollback() {
        EventManager.emit(EventManager.EventType.ROLLBACK_NAMESPACE, { toReleaseId: selectedReleaseId });
    }

    function findReleaseHistory() {
        if ($scope.hasLoadAll || $scope.historyLoading) {
            return;
        }
        var version = queryVersion;
        $scope.historyLoading = true;
        ReleaseHistoryService.findReleaseHistoryByNamespace($scope.pageContext.appId,
            $scope.pageContext.env,
            $scope.pageContext.clusterName,
            $scope.pageContext.namespaceName,
            $scope.page, PAGE_SIZE, activeRange.start, activeRange.end)
            .then(function (result) {
                if (version !== queryVersion) {
                    return;
                }
                $scope.historyLoading = false;
                if ($scope.page == 0) {
                    $(".release-history").removeClass('hidden');
                }

                if (!result || result.length < PAGE_SIZE) {
                    $scope.hasLoadAll = true;
                }

                if (!result || result.length === 0) {
                    return;
                }

                $scope.releaseHistories = $scope.releaseHistories.concat(result);

                if ($scope.page == 0) {
                    var defaultToShowReleaseHistory = result[0];
                    $scope.releaseHistories.forEach(function (history) {
                        if ($scope.pageContext.releaseHistoryId == history.id) {
                            defaultToShowReleaseHistory = history;
                        } else if ($scope.pageContext.releaseId == history.releaseId) {
                            // text namespace doesn't support ALL view
                            if (!$scope.isTextNamespace) {
                                history.viewType = CONFIG_VIEW_TYPE.ALL;
                            }
                            defaultToShowReleaseHistory = history;
                        }
                    });

                    showReleaseHistoryDetail(defaultToShowReleaseHistory);
                }

                $scope.page = $scope.page + 1;

            }, function (result) {
                if (version !== queryVersion) {
                    return;
                }
                $scope.historyLoading = false;
                $(".release-history").removeClass('hidden');
                AppUtil.showErrorMsg(result, $translate.instant('Config.History.LoadingHistoryError'));
            });
    }

    function loadNamespace() {
        ConfigService.load_namespace($scope.pageContext.appId,
            $scope.pageContext.env,
            $scope.pageContext.clusterName,
            $scope.pageContext.namespaceName)
            .then(function (result) {
                $scope.namespace = result;
                $scope.isTextNamespace = result.format != "properties";
                if ($scope.isTextNamespace) {
                    fixTextNamespaceViewType();
                }
                $scope.isConfigHidden = result.isConfigHidden;
                initPermission();
            })
    }

    function showReleaseHistoryDetail(history) {

        $scope.history = history;
        $scope.selectedReleaseHistory = history.id;
        selectedReleaseId = history.releaseId;
        if (!history.viewType) {//default view type
            history.viewType = CONFIG_VIEW_TYPE.DIFF;
            getReleaseDiffConfiguration(history);
        }

    }

    function initPermission() {
        PermissionService.has_release_namespace_permission(
            $scope.pageContext.appId,
            $scope.namespace.baseInfo.namespaceName)
            .then(function (result) {
                if (!result.hasPermission) {
                    PermissionService.has_release_namespace_env_permission(
                        $scope.pageContext.appId,
                        $scope.pageContext.env,
                        $scope.namespace.baseInfo.namespaceName)
                        .then(function (result) {
                            $scope.namespace.hasReleasePermission = result.hasPermission;
                        });
                } else {
                    $scope.namespace.hasReleasePermission = result.hasPermission;
                }
            });
    }

    function fixTextNamespaceViewType() {
        $scope.releaseHistories.forEach(function (history) {
            // text namespace doesn't support ALL view
            if (history.viewType == CONFIG_VIEW_TYPE.ALL) {
                switchConfigViewType(history, CONFIG_VIEW_TYPE.DIFF);
            }
        });
    }

    function switchConfigViewType(history, viewType) {
        history.viewType = viewType;

        if (viewType == CONFIG_VIEW_TYPE.DIFF) {
            getReleaseDiffConfiguration(history);
        }

    }

    function getReleaseDiffConfiguration(history) {

        if (!history.changes) {

            //Set previous release id to master latest release id when branch first gray release.
            if (history.operation == 2 && history.previousReleaseId == 0) {
                history.previousReleaseId = history.operationContext.baseReleaseId;
            }

            ReleaseService.compare($scope.pageContext.env,
                history.previousReleaseId,
                history.releaseId)
                .then(function (result) {
                    history.changes = result.changes;
                })
        }
    }

    function showText(text) {
        $scope.enableTextDiff = false;
        $scope.text = text;
        AppUtil.showModal("#showTextModal");
    }

    function showTextDiff(oldStr, newStr) {
        $scope.enableTextDiff = true;
        $scope.oldStr = oldStr;
        $scope.newStr = newStr;
        AppUtil.showModal('#showTextModal');
    }
}



release_history_module.directive('historyResize', function () {
    return {
        restrict: 'A',
        link: function (scope, element, attrs) {
            var handle = element[0];
            var model = scope.$eval(attrs.historyResize);
            var target = attrs.historyResizeTarget
                ? document.getElementById(attrs.historyResizeTarget)
                : handle.parentElement;
            var reserve = Number(attrs.historyResizeReserve || 0);
            var startX;
            var startWidth;
            var pointerId;

            function resize(width) {
                scope.$apply(function () {
                    var limit = attrs.historyResizeTarget ? target.parentElement.clientWidth - reserve : 640;
                    model.width = Math.min(limit, Math.max(model.minWidth, width));
                });
            }

            element.on('pointerdown', function (event) {
                event = event.originalEvent || event;
                if (event.button !== 0 || pointerId !== undefined) {
                    return;
                }
                event.preventDefault();
                handle.focus();
                pointerId = event.pointerId;
                startX = event.clientX;
                startWidth = target.getBoundingClientRect().width;
                handle.setPointerCapture(pointerId);
            });

            element.on('pointermove', function (event) {
                event = event.originalEvent || event;
                if (event.pointerId === pointerId) {
                    resize(startWidth + event.clientX - startX);
                }
            });

            element.on('lostpointercapture', function () {
                pointerId = undefined;
            });

            element.on('keydown', function (event) {
                if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
                    event.preventDefault();
                    resize(target.getBoundingClientRect().width + (event.key === 'ArrowRight' ? 12 : -12));
                }
            });

            scope.$on('$destroy', function () {
                element.off();
            });
        }
    };
});
