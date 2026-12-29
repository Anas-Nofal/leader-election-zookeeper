package org.example.leaderelection;

import org.apache.zookeeper.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
public class LeaderElectionService {

    private static final Logger log = LoggerFactory.getLogger(LeaderElectionService.class);
    private static final String ELECTION_NAMESPACE = "/election";

    private final ZooKeeper zooKeeper;
    private final String port;
    // كائن واحد للمراقبة، حتى ما يتكرر الـ watch بعد إعادة الاتصال
    private final Watcher predecessorWatcher = this::onPredecessorEvent;

    private String currentZnodeName;
    private volatile boolean leader;

    public LeaderElectionService(ZooKeeper zooKeeper, @Value("${server.port}") String port) {
        this.zooKeeper = zooKeeper;
        this.port = port;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() throws KeeperException, InterruptedException {
        zooKeeper.register(this::onSessionEvent);
        createNamespaceIfMissing();
        volunteerForLeadership();
        electLeader();
    }

    private void createNamespaceIfMissing() throws KeeperException, InterruptedException {
        try {
            zooKeeper.create(ELECTION_NAMESPACE, new byte[]{},
                    ZooDefs.Ids.OPEN_ACL_UNSAFE, CreateMode.PERSISTENT);
        } catch (KeeperException.NodeExistsException e) {
            // موجودة من قبل
        }
    }

    private void volunteerForLeadership() throws KeeperException, InterruptedException {
        String path = zooKeeper.create(ELECTION_NAMESPACE + "/c_", new byte[]{},
                ZooDefs.Ids.OPEN_ACL_UNSAFE, CreateMode.EPHEMERAL_SEQUENTIAL);
        currentZnodeName = path.substring(ELECTION_NAMESPACE.length() + 1);
        log.info("[port {}] my znode: {}", port, currentZnodeName);
    }

    private synchronized void electLeader() throws KeeperException, InterruptedException {
        while (true) {
            List<String> children = zooKeeper.getChildren(ELECTION_NAMESPACE, false);
            Collections.sort(children);
            int index = children.indexOf(currentZnodeName);

            if (index < 0) {
                leader = false;
                log.warn("[port {}] my znode no longer exists", port);
                return;
            }
            if (index == 0) {
                leader = true;
                log.info("[port {}] I'm the LEADER", port);
                return;
            }

            String predecessor = children.get(index - 1);
            if (zooKeeper.exists(ELECTION_NAMESPACE + "/" + predecessor,
                    predecessorWatcher) != null) {
                leader = false;
                log.info("[port {}] I'm a follower, leader: {}, watching: {}",
                        port, children.get(0), predecessor);
                return;
            }
        }
    }

    private void onPredecessorEvent(WatchedEvent event) {
        if (event.getType() != Watcher.Event.EventType.None) {
            reElect();
        }
    }

    private void onSessionEvent(WatchedEvent event) {
        if (event.getType() != Watcher.Event.EventType.None) {
            return;
        }
        switch (event.getState()) {
            case Disconnected -> {
                leader = false;
                log.warn("[port {}] disconnected from ZooKeeper", port);
            }
            case SyncConnected -> {
                log.info("[port {}] reconnected to ZooKeeper", port);
                reElect();
            }
            case Expired -> {
                leader = false;
                log.error("[port {}] session expired, shutting down", port);
                new Thread(() -> System.exit(1)).start();
            }
            default -> { }
        }
    }

    private void reElect() {
        try {
            electLeader();
        } catch (KeeperException e) {
            log.error("Re-election failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public boolean isLeader() {
        return leader;
    }

    public String getCurrentZnodeName() {
        return currentZnodeName;
    }
}