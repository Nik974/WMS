package com.backend.wms.controller;


import com.backend.wms.dto.NotificationDto;
import com.backend.wms.entity.User;
import com.backend.wms.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationRepository repository;

    @GetMapping
    public List<NotificationDto> list(@AuthenticationPrincipal User current) {
        return repository.findTop50ByUserIdOrderByCreatedAtDesc(current.getId()).stream()
                .map(n -> new NotificationDto(
                        n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                        n.getLink(), n.isRead(), n.getCreatedAt()))
                .toList();
    }

    @GetMapping("/unread-count")
    public long unread(@AuthenticationPrincipal User current) {
        return repository.countByUserIdAndReadFalse(current.getId());
    }

    @PostMapping("/{id}/read")
    @Transactional
    public ResponseEntity<Void> read(@PathVariable Long id, @AuthenticationPrincipal User current) {
        repository.markRead(id, current.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    @Transactional
    public ResponseEntity<Void> readAll(@AuthenticationPrincipal User current) {
        repository.markAllRead(current.getId());
        return ResponseEntity.noContent().build();
    }
}
