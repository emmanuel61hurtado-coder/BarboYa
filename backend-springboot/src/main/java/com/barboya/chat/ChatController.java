package com.barboya.chat;

import com.barboya.chat.ChatDtos.Conversation;
import com.barboya.chat.ChatDtos.Message;
import com.barboya.chat.ChatDtos.NewMessage;
import com.barboya.chat.ChatDtos.ReadRequest;
import com.barboya.chat.ChatDtos.Transcript;
import com.barboya.chat.ChatDtos.UnreadOrder;
import com.barboya.common.ClientInfo;
import com.barboya.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ChatController {

    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    @GetMapping("/chat/unread")
    public List<UnreadOrder> unread(@AuthenticationPrincipal AuthUser user) {
        return chat.unread(user.id());
    }

    @GetMapping("/chat/orders/{orderId}")
    public List<Conversation> conversations(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId) {
        return chat.conversations(user.id(), orderId);
    }

    @PostMapping("/chat/orders/{orderId}")
    @ResponseStatus(HttpStatus.CREATED)
    public Message send(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId,
                        @Valid @RequestBody NewMessage body) {
        return chat.send(user.id(), orderId, body);
    }

    @PostMapping("/chat/orders/{orderId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId,
                     @Valid @RequestBody ReadRequest body) {
        chat.markRead(user.id(), orderId, body.from());
    }

    @GetMapping("/admin/orders/{orderId}/messages")
    @PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
    public List<Transcript> review(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID orderId,
                                   HttpServletRequest request) {
        return chat.review(actor.id(), orderId, ClientInfo.from(request));
    }
}
