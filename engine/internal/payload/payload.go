// Package payload mengganti placeholder payload HTTP ala HTTP Injector.
package payload

import (
	"net"
	"regexp"
	"strconv"
	"strings"
)

// DefaultUserAgent dipakai untuk placeholder [ua].
const DefaultUserAgent = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

var placeholderRe = regexp.MustCompile(`(?i)\[(host_port|host|crlf|ua|protocol|port|netdata)\]`)

// Expand mengganti placeholder berikut (case-insensitive):
//
//	[host]      -> host
//	[host_port] -> host:port (host saja bila port <= 0)
//	[port]      -> port
//	[crlf]      -> "\r\n"
//	[ua]        -> DefaultUserAgent
//	[protocol]  -> "HTTP/1.1"
//	[netData]   -> "" (payload tidak menyisipkan body)
func Expand(tpl, host string, port int) string {
	hostPort := host
	if port > 0 {
		hostPort = net.JoinHostPort(host, strconv.Itoa(port))
	}
	return placeholderRe.ReplaceAllStringFunc(tpl, func(m string) string {
		key := strings.ToLower(m[1 : len(m)-1])
		switch key {
		case "host":
			return host
		case "host_port":
			return hostPort
		case "crlf":
			return "\r\n"
		case "ua":
			return DefaultUserAgent
		case "protocol":
			return "HTTP/1.1"
		case "port":
			return strconv.Itoa(port)
		case "netdata":
			return ""
		}
		return m
	})
}
