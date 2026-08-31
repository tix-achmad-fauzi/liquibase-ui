package io.github.liquibaseui.engine.tunnel;

import java.util.Objects;
import java.util.Optional;

public interface SshTunnelGateway {

  SshTunnelSession open(SshTunnelRequest request);

  record SshTunnelRequest(
      String sshHost,
      int sshPort,
      String sshUser,
      String privateKeyPath,
      String remoteHost,
      int remotePort,
      int localPort
  ) {
    public SshTunnelRequest {
      sshHost = required(sshHost, "sshHost");
      sshUser = required(sshUser, "sshUser");
      remoteHost = required(remoteHost, "remoteHost");
      privateKeyPath = optional(privateKeyPath);
      if (sshPort < 1 || sshPort > 65_535) {
        throw new IllegalArgumentException("sshPort must be between 1 and 65535");
      }
      if (remotePort < 1 || remotePort > 65_535) {
        throw new IllegalArgumentException("remotePort must be between 1 and 65535");
      }
      if (localPort < 0 || localPort > 65_535) {
        throw new IllegalArgumentException("localPort must be 0 or between 1 and 65535");
      }
    }

    public Optional<String> privateKeyPathOptional() {
      return Optional.ofNullable(privateKeyPath);
    }
  }

  interface SshTunnelSession extends AutoCloseable {
    int localPort();

    @Override
    void close();
  }

  private static String required(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }

  private static String optional(String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.trim();
    return normalized.isEmpty() ? null : normalized;
  }
}
