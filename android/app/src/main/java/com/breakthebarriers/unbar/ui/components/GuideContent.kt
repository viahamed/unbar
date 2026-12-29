package com.breakthebarriers.unbar.ui.components

import com.breakthebarriers.unbar.R

// The Guide topics of each top-level screen. The Guide used to be
// an accordion card at the top of Home, Servers and Settings; it now opens
// from the book icon in the top bar (GuidePopover) and reads these lists.

val homeGuideGroups: List<TutorialGroup> = listOf(
            TutorialGroup(
                titleRes = R.string.tutorial_home_group_start,
                topics = listOf(
                    TutorialTopic(R.string.tutorial_home_start_title, R.string.tutorial_home_start_body),
                    TutorialTopic(R.string.tutorial_home_detectability_title, R.string.tutorial_home_detectability_body),
                    TutorialTopic(R.string.tutorial_home_menu_title, R.string.tutorial_home_menu_body)
                )
            ),
            TutorialGroup(
                titleRes = R.string.tutorial_home_group_connection,
                topics = listOf(
                    TutorialTopic(R.string.tutorial_home_status_title, R.string.tutorial_home_status_body),
                    TutorialTopic(R.string.tutorial_home_blocked_title, R.string.tutorial_home_blocked_body),
                    TutorialTopic(R.string.tutorial_home_server_ip_title, R.string.tutorial_home_server_ip_body),
                    TutorialTopic(R.string.tutorial_home_mode_title, R.string.tutorial_home_mode_body),
                    TutorialTopic(R.string.tutorial_home_psiphon_title, R.string.tutorial_home_psiphon_body)
                )
            ),
            TutorialGroup(
                titleRes = R.string.tutorial_home_group_cards,
                topics = listOf(
                    TutorialTopic(R.string.tutorial_home_download_upload_title, R.string.tutorial_home_download_upload_body),
                    TutorialTopic(R.string.tutorial_home_latency_title, R.string.tutorial_home_latency_body),
                    TutorialTopic(R.string.tutorial_home_quality_title, R.string.tutorial_home_quality_body),
                    TutorialTopic(R.string.tutorial_home_active_resolvers_title, R.string.tutorial_home_active_resolvers_body),
                    TutorialTopic(R.string.tutorial_home_scan_title, R.string.tutorial_home_scan_body),
                    TutorialTopic(R.string.tutorial_home_today_title, R.string.tutorial_home_today_body),
                    TutorialTopic(R.string.tutorial_home_session_total_title, R.string.tutorial_home_session_total_body),
                    TutorialTopic(R.string.tutorial_home_connection_time_title, R.string.tutorial_home_connection_time_body),
                    TutorialTopic(R.string.tutorial_home_streams_title, R.string.tutorial_home_streams_body)
                )
            )
        )

val serversGuideGroups: List<TutorialGroup> = listOf(
                        TutorialGroup(
                            titleRes = R.string.tutorial_servers_group_add,
                            topics = listOf(
                                TutorialTopic(R.string.tutorial_servers_add_title, R.string.tutorial_servers_add_body),
                                TutorialTopic(R.string.tutorial_servers_import_title, R.string.tutorial_servers_import_body),
                                TutorialTopic(R.string.tutorial_servers_subscription_title, R.string.tutorial_servers_subscription_body)
                            )
                        ),
                        TutorialGroup(
                            titleRes = R.string.tutorial_servers_group_choose,
                            topics = listOf(
                                TutorialTopic(R.string.tutorial_servers_latency_title, R.string.tutorial_servers_latency_body),
                                TutorialTopic(R.string.tutorial_servers_failover_title, R.string.tutorial_servers_failover_body),
                                TutorialTopic(R.string.tutorial_servers_edit_title, R.string.tutorial_servers_edit_body)
                            )
                        )
                    )

val settingsGuideGroups: List<TutorialGroup> = listOf(
                    TutorialGroup(
                        R.string.tutorial_settings_group_connection,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_mode_title, R.string.tutorial_settings_mode_body),
                            TutorialTopic(R.string.tutorial_settings_tcp_title, R.string.tutorial_settings_tcp_body),
                            TutorialTopic(R.string.tutorial_settings_mtu_title, R.string.tutorial_settings_mtu_body),
                            TutorialTopic(R.string.tutorial_settings_answer_title, R.string.tutorial_settings_answer_body),
                            TutorialTopic(R.string.tutorial_settings_nettest_title, R.string.tutorial_settings_nettest_body)
                        )
                    ),
                    TutorialGroup(
                        R.string.tutorial_settings_group_resolvers,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_resolvers_title, R.string.tutorial_settings_resolvers_body),
                            TutorialTopic(R.string.tutorial_settings_test_title, R.string.tutorial_settings_test_body)
                        )
                    ),
                    TutorialGroup(
                        R.string.tutorial_settings_group_psiphon,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_psiphon_title, R.string.tutorial_settings_psiphon_body)
                        )
                    ),
                    TutorialGroup(
                        R.string.tutorial_settings_group_routing,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_bypass_title, R.string.tutorial_settings_bypass_body),
                            TutorialTopic(R.string.tutorial_settings_bypass_list_title, R.string.tutorial_settings_bypass_list_body),
                            TutorialTopic(R.string.tutorial_settings_per_app_title, R.string.tutorial_settings_per_app_body)
                        )
                    ),
                    TutorialGroup(
                        R.string.tutorial_settings_group_protection,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_always_on_title, R.string.tutorial_settings_always_on_body),
                            TutorialTopic(R.string.tutorial_settings_kill_switch_title, R.string.tutorial_settings_kill_switch_body)
                        )
                    ),
                    TutorialGroup(
                        R.string.tutorial_settings_group_proxy,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_proxy_title, R.string.tutorial_settings_proxy_body),
                            TutorialTopic(R.string.tutorial_settings_share_title, R.string.tutorial_settings_share_body),
                            TutorialTopic(R.string.tutorial_settings_bandwidth_title, R.string.tutorial_settings_bandwidth_body)
                        )
                    ),
                    TutorialGroup(
                        R.string.tutorial_settings_group_system,
                        listOf(
                            TutorialTopic(R.string.tutorial_settings_appearance_title, R.string.tutorial_settings_appearance_body),
 // (next) Backup card: what the file holds and what it leaves out
                            TutorialTopic(R.string.tutorial_settings_backup_title, R.string.tutorial_settings_backup_body),
 // notification: server name + speeds
                            TutorialTopic(R.string.tutorial_settings_notification_title, R.string.tutorial_settings_notification_body),
 // battery optimization + notification permission, history, appearance
                            TutorialTopic(R.string.tutorial_settings_battery_title, R.string.tutorial_settings_battery_body),
 // Settings order: diagnostic logs, view logs, history, paths.
                            TutorialTopic(R.string.tutorial_settings_logs_title, R.string.tutorial_settings_logs_body),
                            TutorialTopic(R.string.tutorial_settings_history_title, R.string.tutorial_settings_history_body),
                            TutorialTopic(R.string.tutorial_settings_paths_title, R.string.tutorial_settings_paths_body),
 // privacy: fetches via tunnel, hashed networks, no backups
                            TutorialTopic(R.string.tutorial_settings_privacy_title, R.string.tutorial_settings_privacy_body)
                        )
                    )
                )
