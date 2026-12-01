package com.helianhealth.iflow.gateway.rest;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
public class OpenApiController {

    private final OpenApiService openApiService;
    private final OpenApiRequestReader requestReader;

    public OpenApiController(OpenApiService openApiService, OpenApiRequestReader requestReader) {
        this.openApiService = openApiService;
        this.requestReader = requestReader;
    }

    @RequestMapping(value = OpenApiPaths.MAPPING, method = RequestMethod.POST)
    public ResponseEntity<String> invokeOpenApi(HttpServletRequest httpRequest) {
        return invoke(httpRequest);
    }

    @RequestMapping(value = OpenApiPaths.MAPPING, method = RequestMethod.GET)
    public ResponseEntity<String> invokeOpenApiGet(HttpServletRequest httpRequest) {
        return invoke(httpRequest);
    }

    private ResponseEntity<String> invoke(HttpServletRequest request) {
        List<MediaType> acceptedTypes;
        try {
            acceptedTypes = MediaType.parseMediaTypes(Collections.list(request.getHeaders(HttpHeaders.ACCEPT)));
        } catch (InvalidMediaTypeException e) {
            return notAcceptable();
        }
        if (OpenApiService.RESPONSE_TYPES.stream().noneMatch(type -> accepts(acceptedTypes, type))) {
            return notAcceptable();
        }

        ResponseEntity<String> response = openApiService.invoke(requestReader.read(request));
        if (!accepts(acceptedTypes, response.getHeaders().getContentType())) {
            return notAcceptable();
        }
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders()).varyBy(HttpHeaders.ACCEPT).body(response.getBody());
    }

    private static boolean accepts(List<MediaType> acceptedTypes, MediaType contentType) {
        if (acceptedTypes.isEmpty()) {
            return true;
        }
        MediaType mostSpecific = null;
        double quality = 0;
        for (MediaType accepted : acceptedTypes) {
            if (!accepted.includes(contentType)) {
                continue;
            }
            // q 只决定可接受性，不计入媒体范围的具体程度。
            MediaType range = accepted.removeQualityValue();
            if (!matchesParameters(range, contentType)) {
                continue;
            }
            if (mostSpecific == null || range.isMoreSpecific(mostSpecific)) {
                mostSpecific = range;
                quality = accepted.getQualityValue();
            } else if (!mostSpecific.isMoreSpecific(range)) {
                quality = Math.max(quality, accepted.getQualityValue());
            }
        }
        return quality > 0;
    }

    private static boolean matchesParameters(MediaType range, MediaType contentType) {
        return range.getParameters().entrySet().stream().allMatch(parameter -> {
            String name = parameter.getKey();
            if ("charset".equalsIgnoreCase(name)) {
                return range.getCharset().equals(contentType.getCharset());
            }
            return parameter.getValue().equals(contentType.getParameter(name));
        });
    }

    private static ResponseEntity<String> notAcceptable() {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).varyBy(HttpHeaders.ACCEPT).build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> invalidRequest(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", exception.getStatusCode().value(), "message", exception.getReason()));
    }
}
