/*
 ============================================================================
 Name        : hev-main.h
 Author      : hev <r@hev.cc>
 Copyright   : Copyright (c) 2019 - 2023 hev
 Description : Main
 ============================================================================
 */

#ifndef __HEV_MAIN_H__
#define __HEV_MAIN_H__

#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * hev_socks5_tunnel_main:
 * @config_path: config file path
 * @tun_fd: tunnel file descriptor
 *
 * Start and run the socks5 tunnel, this function will blocks until the
 * hev_socks5_tunnel_quit is called or an error occurs.
 *
 * Returns: returns zero on successful, otherwise returns -1.
 *
 * Since: 2.4.6
 */
int hev_socks5_tunnel_main (const char *config_path, int tun_fd);

/**
 * hev_socks5_tunnel_main_from_file:
 * @config_path: config file path
 * @tun_fd: tunnel file descriptor
 *
 * Start and run the socks5 tunnel, this function will blocks until the
 * hev_socks5_tunnel_quit is called or an error occurs.
 *
 * Returns: returns zero on successful, otherwise returns -1.
 *
 * Since: 2.6.7
 */
int hev_socks5_tunnel_main_from_file (const char *config_path, int tun_fd);

/**
 * hev_socks5_tunnel_main_from_str:
 * @config_str: string config
 * @config_len: the byte length of string config
 * @tun_fd: tunnel file descriptor
 *
 * Start and run the socks5 tunnel, this function will blocks until the
 * hev_socks5_tunnel_quit is called or an error occurs.
 *
 * Returns: returns zero on successful, otherwise returns -1.
 *
 * Since: 2.6.7
 */
int hev_socks5_tunnel_main_from_str (const unsigned char *config_str,
                                     unsigned int config_len, int tun_fd);

/**
 * hev_socks5_tunnel_quit:
 *
 * Stop the socks5 tunnel.
 *
 * Since: 2.4.6
 */
void hev_socks5_tunnel_quit (void);

/**
 * hev_socks5_tunnel_set_reject_quic:
 * @enabled: whether QUIC (UDP port 443) is answered with ICMP Port
 * Unreachable so apps fall back to TCP at once.
 *
 * Local Unbar addition (1.0.13). Default: enabled.
 */
void hev_socks5_tunnel_set_reject_quic (int enabled);

/**
 * hev_socks5_tunnel_set_reject_non_dns_udp:
 * @enabled: whether non-DNS UDP (any UDP destination port other than
 * 53) is answered with ICMP Port Unreachable so apps fall back to TCP
 * at once.
 *
 * Local Unbar addition (1.0.13). Default: enabled since 1.0.37 (this
 * comment said "disabled" until 1.0.5-beta48).
 */
void hev_socks5_tunnel_set_reject_non_dns_udp (int enabled);

/**
 * hev_socks5_tunnel_stats:
 * @tx_packets (out): transmitted packets
 * @tx_bytes (out): transmitted bytes
 * @rx_packets (out): received packets
 * @rx_bytes (out): received bytes
 *
 * Retrieve tunnel interface traffic statistics.
 *
 * Since: 2.6.5
 */
void hev_socks5_tunnel_stats (size_t *tx_packets, size_t *tx_bytes,
                              size_t *rx_packets, size_t *rx_bytes);

/* Local Unbar addition (1.0.5-beta36): UDP rejected with ICMP (QUIC and
 * non-DNS UDP), already included in the tx counters above. */
void hev_socks5_tunnel_udp_reject_stats (size_t *packets, size_t *bytes);
void hev_socks5_tunnel_tcp_diag_stats (size_t *dup_seg, size_t *oow_seg,
                                  size_t *drop_no_pcb, size_t *drop_err_mem,
                                  size_t *drop_other);

#ifdef __cplusplus
}
#endif

#endif /* __HEV_MAIN_H__ */
