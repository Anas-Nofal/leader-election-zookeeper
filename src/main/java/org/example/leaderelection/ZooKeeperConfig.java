package org.example.leaderelection;

import org.apache.zookeeper.Watcher;
import org.apache.zookeeper.ZooKeeper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Configuration
public class ZooKeeperConfig {

    @Bean(destroyMethod = "close")
    public ZooKeeper zooKeeper(@Value("${zookeeper.address}") String address,
                               @Value("${zookeeper.session-timeout}") int sessionTimeout)
            throws IOException, InterruptedException {

        CountDownLatch connected = new CountDownLatch(1);

        ZooKeeper zooKeeper = new ZooKeeper(address, sessionTimeout, event -> {
            if (event.getState() == Watcher.Event.KeeperState.SyncConnected) {
                connected.countDown();
            }
        });

        if (!connected.await(10, TimeUnit.SECONDS)) {
            zooKeeper.close();
            throw new IllegalStateException("Cannot connect to ZooKeeper at " + address);
        }

        System.out.println("Successfully connected to ZooKeeper");
        return zooKeeper;
    }
}