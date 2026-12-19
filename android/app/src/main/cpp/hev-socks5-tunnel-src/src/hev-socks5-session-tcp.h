/*
 ============================================================================
 Name        : hev-socks5-session-tcp.h
 Author      : hev <r@hev.cc>
 Copyright   : Copyright (c) 2017 - 2023 hev
 Description : Socks5 Session TCP
 ============================================================================
 */

#ifndef __HEV_SOCKS5_SESSION_TCP_H__
#define __HEV_SOCKS5_SESSION_TCP_H__

#include <hev-ring-buffer.h>
#include <hev-socks5-client-tcp.h>

#include "hev-socks5-session.h"

#define HEV_SOCKS5_SESSION_TCP(p) ((HevSocks5SessionTCP *)p)
#define HEV_SOCKS5_SESSION_TCP_CLASS(p) ((HevSocks5SessionTCPClass *)p)
#define HEV_SOCKS5_SESSION_TCP_TYPE (hev_socks5_session_tcp_class ())

typedef struct _HevSocks5SessionTCP HevSocks5SessionTCP;
typedef struct _HevSocks5SessionTCPClass HevSocks5SessionTCPClass;

struct _HevSocks5SessionTCP
{
    HevSocks5ClientTCP base;

    HevSocks5SessionData data;

    struct pbuf *queue;
    struct tcp_pcb *pcb;
    HevTaskMutex *mutex;
    HevRingBuffer *buffer;
    int pcb_eof;
    /* Local Unbar addition (1.0.38): per-session 1/sec rate-limit
     * timestamp for the tcp_sent diagnostic log (was one
     * file-global shared by all sessions). Zero-initialised by
     * hev_malloc0 in hev_socks5_session_tcp_new. */
    long sent_last_log_ms;
    /* Local Unbar addition (1.0.5-beta48): per-session splice_f EAGAIN
     * stall clock - stall_active is set on the first EAGAIN of a run
     * and cleared by a successful write or a real error,
     * stall_since_ms is when the run began, stall_last_log_ms is the
     * 1/sec rate-limit for its log line. These were file-globals
     * shared by all sessions. Zero-initialised by hev_malloc0. */
    int stall_active;
    long stall_since_ms;
    long stall_last_log_ms;
    /* (1.0.5-beta49) set when the stall clock passed STALL_KILL_MS. */
    int stall_killed;
    /* (1.0.7-beta15) for the stall-kill log: when the session began and
     * its destination port (Telegram DCs: 443/5222/80). */
    long born_ms;
    int dport;
};

struct _HevSocks5SessionTCPClass
{
    HevSocks5ClientTCPClass base;

    HevSocks5SessionIface session;
};

HevObjectClass *hev_socks5_session_tcp_class (void);

int hev_socks5_session_tcp_construct (HevSocks5SessionTCP *self,
                                      struct tcp_pcb *pcb, HevTaskMutex *mutex);

HevSocks5SessionTCP *hev_socks5_session_tcp_new (struct tcp_pcb *pcb,
                                                 HevTaskMutex *mutex);

#endif /* __HEV_SOCKS5_SESSION_TCP_H__ */
