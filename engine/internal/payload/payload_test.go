package payload

import (
	"strings"
	"testing"
)

func TestExpandAllPlaceholders(t *testing.T) {
	tpl := "CONNECT [host_port] [protocol][crlf]Host: [host][crlf]User-Agent: [ua][crlf]Port: [port][crlf]Body: [netData][crlf][crlf]"
	got := Expand(tpl, "www.example.com", 443)
	want := "CONNECT www.example.com:443 HTTP/1.1\r\nHost: www.example.com\r\nUser-Agent: " + DefaultUserAgent + "\r\nPort: 443\r\nBody: \r\n\r\n"
	if got != want {
		t.Fatalf("Expand tidak sesuai:\n got: %q\nwant: %q", got, want)
	}
	if strings.Contains(got, "[") {
		t.Fatalf("masih ada placeholder: %q", got)
	}
}

func TestExpandCaseInsensitiveAndDefaultPayload(t *testing.T) {
	got := Expand("GET [HOST] [Host_Port] [CRLF][Crlf]", "bug.test", 8080)
	want := "GET bug.test bug.test:8080 \r\n\r\n"
	if got != want {
		t.Fatalf("got %q want %q", got, want)
	}

	def := Expand("CONNECT [host_port] HTTP/1.1[crlf]\nHost: [host][crlf]\nUser-Agent: [ua][crlf]\nConnection: Keep-Alive[crlf][crlf]", "sg01.lapis.net", 443)
	if def != "CONNECT sg01.lapis.net:443 HTTP/1.1\r\n\nHost: sg01.lapis.net\r\n\nUser-Agent: "+DefaultUserAgent+"\r\n\nConnection: Keep-Alive\r\n\r\n" {
		t.Fatalf("payload default salah: %q", def)
	}
}

func TestExpandWithoutPort(t *testing.T) {
	got := Expand("[host_port]|[port]|[unknown]", "h", 0)
	if got != "h|0|[unknown]" {
		t.Fatalf("got %q", got)
	}
}
