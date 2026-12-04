package com.barboya.blockchain;

import com.barboya.blockchain.ChainService.Anchor;
import com.barboya.blockchain.ChainService.Overview;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/blockchain")
@PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
public class AdminChainController {

    private final ChainService chain;

    public AdminChainController(ChainService chain) {
        this.chain = chain;
    }

    @GetMapping
    public Overview overview() {
        return chain.overview();
    }

    @PostMapping("/{id}/retry")
    public Anchor retry(@PathVariable UUID id) {
        return chain.retry(id);
    }
}
