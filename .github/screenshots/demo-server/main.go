// Demo backend for the F-Droid screenshot run (CI only, never shipped).
//
// Two Soar tunnel servers with throw-away keys and made-up zones under
// demo.example.com, plus a small DNS forwarder: the emulator's DNS traffic
// is redirected here by iptables, queries for the demo zones go to the
// Soar servers and everything else goes to a public resolver. A little
// random delay makes the resolver latencies look like a real network.
package main

import (
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"encoding/base64"
	"encoding/binary"
	"encoding/json"
	"flag"
	"io"
	"log"
	mrand "math/rand/v2"
	"net"
	"os"
	"strings"
	"time"

	"github.com/getlantern/soar"
)

type backend struct {
	Zone   string `json:"zone"`
	PubKey string `json:"pubkey"`
	addr   string
}

var (
	backends []*backend
	upstream string
	minDelay = 14 * time.Millisecond
	jitter   = 40 * time.Millisecond
)

func qname(msg []byte) string {
	if len(msg) < 13 {
		return ""
	}
	var b strings.Builder
	i := 12
	for i < len(msg) {
		l := int(msg[i])
		if l == 0 || l&0xC0 != 0 || i+1+l > len(msg) {
			break
		}
		if b.Len() > 0 {
			b.WriteByte('.')
		}
		b.Write(msg[i+1 : i+1+l])
		i += 1 + l
	}
	return strings.ToLower(b.String())
}

func route(msg []byte) (string, bool) {
	n := qname(msg)
	for _, be := range backends {
		if n == be.Zone || strings.HasSuffix(n, "."+be.Zone) {
			return be.addr, true
		}
	}
	return upstream, false
}

func exchange(msg []byte) []byte {
	addr, tunnel := route(msg)
	if tunnel {
		time.Sleep(minDelay + time.Duration(mrand.Int64N(int64(jitter))))
	}
	c, err := net.Dial("udp", addr)
	if err != nil {
		return nil
	}
	defer c.Close()
	c.SetDeadline(time.Now().Add(8 * time.Second))
	if _, err := c.Write(msg); err != nil {
		return nil
	}
	buf := make([]byte, 65535)
	n, err := c.Read(buf)
	if err != nil {
		return nil
	}
	return buf[:n]
}

func main() {
	listen := flag.String("listen", "127.0.0.1:5300", "forwarder address (UDP+TCP)")
	flag.StringVar(&upstream, "upstream", "8.8.8.8:53", "resolver for everything else")
	zones := flag.String("zones", "t.demo.example.com,a.demo.example.com", "demo zones")
	out := flag.String("out", "demo-servers.json", "where to write zones and public keys")
	flag.Parse()
	ctx := context.Background()

	for _, z := range strings.Split(*zones, ",") {
		pub, priv, _ := ed25519.GenerateKey(rand.Reader)
		pc, err := net.ListenPacket("udp", "127.0.0.1:0")
		if err != nil {
			log.Fatal(err)
		}
		be := &backend{Zone: z, PubKey: base64.StdEncoding.EncodeToString(pub), addr: pc.LocalAddr().String()}
		backends = append(backends, be)
		go func() {
			err := soar.Serve(ctx, pc, soar.ServerConfig{
				Zone: z, PrivateKey: priv,
				MaxStreams: 256, StreamWindow: 512 << 10, SendBuffer: 512 << 10,
				MaxBytesPerPrefix: 256 << 20, IdleTimeout: 180 * time.Second,
			})
			log.Printf("soar %s stopped: %v", z, err)
		}()
		log.Printf("soar zone %s on %s", z, be.addr)
	}
	j, _ := json.MarshalIndent(backends, "", "  ")
	if err := os.WriteFile(*out, j, 0o644); err != nil {
		log.Fatal(err)
	}

	pc, err := net.ListenPacket("udp", *listen)
	if err != nil {
		log.Fatal(err)
	}
	go func() {
		buf := make([]byte, 65535)
		for {
			n, a, err := pc.ReadFrom(buf)
			if err != nil {
				log.Fatal(err)
			}
			msg := append([]byte(nil), buf[:n]...)
			go func() {
				if r := exchange(msg); r != nil {
					pc.WriteTo(r, a)
				}
			}()
		}
	}()
	ln, err := net.Listen("tcp", *listen)
	if err != nil {
		log.Fatal(err)
	}
	log.Printf("forwarder on %s (udp+tcp), upstream %s", *listen, upstream)
	for {
		c, err := ln.Accept()
		if err != nil {
			log.Fatal(err)
		}
		go func() {
			defer c.Close()
			for {
				c.SetDeadline(time.Now().Add(20 * time.Second))
				var l [2]byte
				if _, err := io.ReadFull(c, l[:]); err != nil {
					return
				}
				msg := make([]byte, binary.BigEndian.Uint16(l[:]))
				if _, err := io.ReadFull(c, msg); err != nil {
					return
				}
				r := exchange(msg)
				if r == nil {
					return
				}
				binary.BigEndian.PutUint16(l[:], uint16(len(r)))
				if _, err := c.Write(append(l[:], r...)); err != nil {
					return
				}
			}
		}()
	}
}
