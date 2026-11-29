package dev.meanmail.directives.catalog.nginx.http

import dev.meanmail.directives.catalog.Directive
import dev.meanmail.directives.catalog.NginxModule

// https://nginx.org/en/docs/http/ngx_http_tunnel_module.html

val ngx_http_tunnel_module = NginxModule(
    name = "ngx_http_tunnel_module",
    description = "Forwards HTTP CONNECT requests as tunnels"
)

val tunnelBind = Directive(
    name = "tunnel_bind",
    description = "Selects the local address for outgoing tunnel connections",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelBufferSize = Directive(
    name = "tunnel_buffer_size",
    description = "Sets the buffer size used to relay tunneled data",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelConnectTimeout = Directive(
    name = "tunnel_connect_timeout",
    description = "Sets the timeout for connecting to the tunnel destination",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelNextUpstream = Directive(
    name = "tunnel_next_upstream",
    description = "Controls when to retry a tunnel connection with another upstream server",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelNextUpstreamTimeout = Directive(
    name = "tunnel_next_upstream_timeout",
    description = "Limits the time spent retrying upstream tunnel connections",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelNextUpstreamTries = Directive(
    name = "tunnel_next_upstream_tries",
    description = "Limits the number of upstream tunnel connection attempts",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelPass = Directive(
    name = "tunnel_pass",
    description = "Enables forwarding of HTTP CONNECT requests to a tunnel destination",
    context = listOf(server, location, locationIf),
    module = ngx_http_tunnel_module
)

val tunnelReadTimeout = Directive(
    name = "tunnel_read_timeout",
    description = "Sets the idle timeout between reads from the tunnel destination",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelSendLowat = Directive(
    name = "tunnel_send_lowat",
    description = "Sets a low-water mark for writes to the tunnel destination",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelSendTimeout = Directive(
    name = "tunnel_send_timeout",
    description = "Sets the idle timeout between writes to the tunnel destination",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelSocketKeepalive = Directive(
    name = "tunnel_socket_keepalive",
    description = "Toggles TCP keepalive on outgoing tunnel connections",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelSocketReceiveBuffer = Directive(
    name = "tunnel_socket_rcvbuf",
    description = "Sets the receive buffer size for outgoing upstream sockets",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)

val tunnelSocketSendBuffer = Directive(
    name = "tunnel_socket_sndbuf",
    description = "Sets the send buffer size for outgoing upstream sockets",
    context = listOf(http, server, location),
    module = ngx_http_tunnel_module
)
