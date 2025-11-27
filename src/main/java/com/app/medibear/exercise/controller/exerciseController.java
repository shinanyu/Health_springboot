package com.app.medibear.exercise.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@RestController
@RequestMapping("/exercise")
public class    exerciseController {

    private final RestTemplate rest = new RestTemplate();

    // 제일 안전. json타입만 받는다 명시적 선언
    @PostMapping(value="/analyze",
            consumes=MediaType.APPLICATION_JSON_VALUE,
            produces=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> analyze(@RequestBody String rawJson) throws Exception {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> req = new HttpEntity<>(rawJson, h);

        // 1) FastAPI에 분석 요청
        ResponseEntity<String> analysisRes =
                rest.postForEntity("http://localhost:5000/analyze", req, String.class);

        if (!analysisRes.getStatusCode().is2xxSuccessful()) {
            return ResponseEntity.status(analysisRes.getStatusCode())
                    .body(analysisRes.getBody());
        }

        String analysisBody = analysisRes.getBody(); // 예: {"analysis": {...}}

        // 2) rawJson에서 userId, message 추출
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(rawJson);
        String userId = root.path("userId").asText("");
        String message = root.path("message").asText("");

        // 3) analysisBody에서 analysis만 꺼내기
        JsonNode analysisRoot = mapper.readTree(analysisBody);
        JsonNode analysisNode = analysisRoot.path("analysis");

        // 4) LLM 서버로 보낼 payload 만들기
        ObjectNode llmPayload = mapper.createObjectNode();
        llmPayload.put("user_id", userId);
        llmPayload.put("message", message);
        llmPayload.set("analysis", analysisNode);

        System.out.println("llm에 보내는 데이터: " + llmPayload.toString());

        String llmJson = mapper.writeValueAsString(llmPayload);

        HttpEntity<String> llmReq = new HttpEntity<>(llmJson, h);

        System.out.println("llm서버로 요청 보냄");
        ResponseEntity<String> llmRes =
                rest.postForEntity("http://localhost:7000/chat_with_analysis", llmReq, String.class);

        if (!llmRes.getStatusCode().is2xxSuccessful()) {
            return ResponseEntity.status(llmRes.getStatusCode())
                    .body(llmRes.getBody());
        }

        // LLM 응답에서 answer만 뽑아서, analysis도 함께 프론트로 내려주고 싶다면:
        JsonNode llmRoot = mapper.readTree(llmRes.getBody());
        String answer = llmRoot.path("answer").asText("");

        ObjectNode finalRes = mapper.createObjectNode();
        finalRes.put("answer", answer);
        finalRes.set("analysis", analysisNode);

        String finalJson = mapper.writeValueAsString(finalRes);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(finalJson);
    }

}
