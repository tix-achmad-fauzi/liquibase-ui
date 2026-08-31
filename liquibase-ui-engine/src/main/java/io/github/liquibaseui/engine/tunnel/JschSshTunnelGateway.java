package io.github.liquibaseui.engine.tunnel;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import java.util.Objects;

public class JschSshTunnelGateway implements SshTunnelGateway {

  @Override
  public SshTunnelSession open(SshTunnelRequest request) {
    Objects.requireNonNull(request, "request is required");
    Session session = null;
    try {
      JSch jsch = new JSch();
      request.privateKeyPathOptional().ifPresent(path -> addIdentity(jsch, path));
      session = jsch.getSession(request.sshUser(), request.sshHost(), request.sshPort());
      session.setConfig("StrictHostKeyChecking", "no");
      session.connect(10_000);
      int localPort = session.setPortForwardingL(request.localPort(), request.remoteHost(), request.remotePort());
      return new ActiveSession(session, localPort);
    } catch (JSchException exception) {
      if (session != null && session.isConnected()) {
        session.disconnect();
      }
      throw new IllegalStateException("Unable to establish SSH tunnel", exception);
    }
  }

  private static void addIdentity(JSch jsch, String path) {
    try {
      jsch.addIdentity(path);
    } catch (JSchException exception) {
      throw new IllegalStateException("Unable to load SSH key: " + path, exception);
    }
  }

  private static final class ActiveSession implements SshTunnelSession {
    private final Session session;
    private final int localPort;

    private ActiveSession(Session session, int localPort) {
      this.session = session;
      this.localPort = localPort;
    }

    @Override
    public int localPort() {
      return localPort;
    }

    @Override
    public void close() {
      if (session.isConnected()) {
        session.disconnect();
      }
    }
  }
}
