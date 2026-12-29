# Distributed Leader Election with Spring Boot and Apache ZooKeeper

Several instances of the same Spring Boot service elect exactly one leader through ZooKeeper. If the leader stops, another instance takes over automatically.

## Stack

- Java 17 (compile target)
- Spring Boot 4.2.1
- Apache ZooKeeper client 3.9.1

## How it works

1. Each instance creates an `EPHEMERAL_SEQUENTIAL` znode under `/election` (for example `/election/c_0000000005`).
2. The instance that owns the smallest sequence number is the leader.
3. Every other instance watches only the znode just before its own. This avoids the herd effect: one failure wakes one instance, not all of them.
4. When a session ends, ZooKeeper deletes its ephemeral znode. The watcher is notified and checks the order again.

## Failure handling

| Event | Behavior |
|---|---|
| Leader stops | The next instance in order becomes leader |
| Follower stops | The instance behind it watches the one before the stopped instance |
| Connection lost | The instance stops reporting itself as leader |
| Connection restored | The instance runs the election check again |
| Session expired | The application exits and has to be restarted |

## Project files

| File | Role |
|---|---|
| `LeaderElectionApplication` | Application entry point |
| `ZooKeeperConfig` | Creates the ZooKeeper connection |
| `LeaderElectionService` | Election, re-election and session events |
| `StatusController` | `GET /status` |

`LeaderElection` and `WatchersAndTriggers` are the earlier plain Java exercises. The Spring Boot application does not use them.

## Run

Start ZooKeeper on `127.0.0.1:2181`. If its AdminServer conflicts with port 8080, set `admin.serverPort=9990` in `zoo.cfg`.

Build, then start each instance in its own terminal:

```bash
mvn clean package
java -jar target/leader-election-1.0-SNAPSHOT.jar --server.port=8080
java -jar target/leader-election-1.0-SNAPSHOT.jar --server.port=8081
java -jar target/leader-election-1.0-SNAPSHOT.jar --server.port=8082
```

Check the role of an instance at `http://localhost:8080/status`.

## Test scenarios

1. Start 8080, 8081 and 8082 in that order. 8080 is the leader.
2. Stop 8081. 8082 stays a follower and now watches the znode of 8080.
3. Stop 8080. 8082 becomes the leader.
