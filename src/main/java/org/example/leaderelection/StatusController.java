package org.example.leaderelection;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class StatusController {

    private final LeaderElectionService electionService;
    private final String port;

    public StatusController(LeaderElectionService electionService,
                            @Value("${server.port}") String port) {
        this.electionService = electionService;
        this.port = port;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        boolean leader = electionService.isLeader();
        return Map.of(
                "port", port,
                "znode", String.valueOf(electionService.getCurrentZnodeName()),
                "role", leader ? "LEADER" : "FOLLOWER"
        );
    }
}