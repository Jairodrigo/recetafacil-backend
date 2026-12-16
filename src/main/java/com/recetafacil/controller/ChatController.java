package com.recetafacil.controller;

import com.recetafacil.dto.ChatDtos.ChatRequest;
import com.recetafacil.dto.ChatDtos.ChatResponse;
import com.recetafacil.service.ChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    public ChatResponse preguntar(@AuthenticationPrincipal Long usuarioId, @Valid @RequestBody ChatRequest req) {
        return chatService.responder(usuarioId, req);
    }
}
