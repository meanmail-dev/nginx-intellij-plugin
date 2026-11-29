package dev.meanmail.directives.catalog.nginx.http

import dev.meanmail.directives.catalog.Directive
import dev.meanmail.directives.catalog.NginxModule

// https://nginx.org/en/docs/http/ngx_http_json_module.html

val ngx_http_json_module = NginxModule(
    name = "ngx_http_json_module",
    description = "Extracts values from JSON into Nginx variables"
)

val jsonMaxDepth = Directive(
    name = "json_max_depth",
    description = "Limits the nesting depth of JSON values being parsed",
    context = listOf(http),
    module = ngx_http_json_module
)

val jsonSet = Directive(
    name = "json_set",
    description = "Assigns a value extracted from JSON to an Nginx variable",
    context = listOf(http),
    module = ngx_http_json_module
)
