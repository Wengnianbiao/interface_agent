package com.helianhealth.iflow.gateway.rest;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Open API 入站服务。
 */
public interface OpenApiService {

    MediaType XML_RESPONSE_TYPE = new MediaType(MediaType.APPLICATION_XML, StandardCharsets.UTF_8);
    MediaType TEXT_RESPONSE_TYPE = new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8);
    List<MediaType> RESPONSE_TYPES = List.of(MediaType.APPLICATION_JSON, XML_RESPONSE_TYPE, TEXT_RESPONSE_TYPE);

    /** 返回已生成的正文及其实际 Content-Type。 */
    ResponseEntity<String> invoke(OpenApiRequest request);
}
