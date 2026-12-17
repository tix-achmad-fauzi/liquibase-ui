package io.github.liquibaseui.app.view.connections;

import io.github.liquibaseui.core.domain.project.DatabaseConnection.SshTunnelProfile;

/** SSH tunnel fields of a {@link ConnectionDraft}, bound by the tunnel section of the form. */
abstract class TunnelDraft {

  private boolean tunnelEnabled;
  private String sshHost;
  private Integer sshPort = 22;
  private String sshUser;
  private String privateKeyPath;
  private String remoteHost;
  private Integer remotePort;
  private Integer localPort;

  /** Copies a saved profile into the fields and enables the tunnel. */
  final void loadTunnel(SshTunnelProfile tunnel) {
    tunnelEnabled = true;
    sshHost = tunnel.sshHost();
    sshPort = tunnel.sshPort();
    sshUser = tunnel.sshUser();
    privateKeyPath = tunnel.privateKeyPath();
    remoteHost = tunnel.remoteHost();
    remotePort = tunnel.remotePort();
    localPort = tunnel.localPort();
  }

  /** The profile described by the fields, or null when the tunnel is off or unsupported. */
  final SshTunnelProfile toTunnel(boolean supported) {
    return tunnelEnabled && supported
        ? new SshTunnelProfile(sshHost, sshPort == null ? 0 : sshPort, sshUser, privateKeyPath, remoteHost,
            remotePort == null ? 0 : remotePort, localPort)
        : null;
  }

  boolean isTunnelEnabled() {
    return tunnelEnabled;
  }

  void setTunnelEnabled(boolean tunnelEnabled) {
    this.tunnelEnabled = tunnelEnabled;
  }

  String getSshHost() {
    return sshHost;
  }

  void setSshHost(String sshHost) {
    this.sshHost = sshHost;
  }

  Integer getSshPort() {
    return sshPort;
  }

  void setSshPort(Integer sshPort) {
    this.sshPort = sshPort;
  }

  String getSshUser() {
    return sshUser;
  }

  void setSshUser(String sshUser) {
    this.sshUser = sshUser;
  }

  String getPrivateKeyPath() {
    return privateKeyPath;
  }

  void setPrivateKeyPath(String privateKeyPath) {
    this.privateKeyPath = privateKeyPath;
  }

  String getRemoteHost() {
    return remoteHost;
  }

  void setRemoteHost(String remoteHost) {
    this.remoteHost = remoteHost;
  }

  Integer getRemotePort() {
    return remotePort;
  }

  void setRemotePort(Integer remotePort) {
    this.remotePort = remotePort;
  }

  Integer getLocalPort() {
    return localPort;
  }

  void setLocalPort(Integer localPort) {
    this.localPort = localPort;
  }
}
