package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import java.util.function.BooleanSupplier;

/** The optional SSH tunnel fields; required only while the tunnel is on and the engine supports it. */
class TunnelSection extends Composite<Div> {

  private final Checkbox enabled = new Checkbox();
  private final FormLayout fields = new FormLayout();
  private final BooleanSupplier supported;

  TunnelSection(FormBinding form, BooleanSupplier supported, Runnable onToggle) {
    this.supported = supported;
    enabled.setId("connection-tunnelEnabled");
    enabled.setLabel(getTranslation("connections.form.tunnelEnabled"));
    enabled.addValueChangeListener(event -> onToggle.run());
    fields.setId("connection-tunnel-fields");
    TextField sshHost = form.textField("sshHost");
    IntegerField sshPort = form.integerField("sshPort");
    TextField sshUser = form.textField("sshUser");
    TextField privateKeyPath = form.textField("privateKeyPath");
    TextField remoteHost = form.textField("remoteHost");
    IntegerField remotePort = form.integerField("remotePort");
    IntegerField localPort = form.integerField("localPort");
    fields.add(sshHost, sshPort, sshUser, privateKeyPath, remoteHost, remotePort, localPort);
    BooleanSupplier tunnel = () -> enabled.getValue() && supported.getAsBoolean();
    form.requiredWhen(sshHost, tunnel, ConnectionDraft::getSshHost, ConnectionDraft::setSshHost);
    form.portWhen(sshPort, tunnel, true, ConnectionDraft::getSshPort, ConnectionDraft::setSshPort);
    form.requiredWhen(sshUser, tunnel, ConnectionDraft::getSshUser, ConnectionDraft::setSshUser);
    form.binder().forField(privateKeyPath)
        .bind(ConnectionDraft::getPrivateKeyPath, ConnectionDraft::setPrivateKeyPath);
    form.requiredWhen(remoteHost, tunnel, ConnectionDraft::getRemoteHost, ConnectionDraft::setRemoteHost);
    form.portWhen(remotePort, tunnel, true, ConnectionDraft::getRemotePort, ConnectionDraft::setRemotePort);
    form.portWhen(localPort, tunnel, false, ConnectionDraft::getLocalPort, ConnectionDraft::setLocalPort);
    form.binder().forField(enabled).bind(ConnectionDraft::isTunnelEnabled, ConnectionDraft::setTunnelEnabled);
    getContent().add(enabled, fields);
  }

  /** Shows the checkbox where the engine supports a tunnel, and its fields while it is checked. */
  void apply() {
    boolean tunnelSupported = supported.getAsBoolean();
    enabled.setVisible(tunnelSupported);
    fields.setVisible(tunnelSupported && enabled.getValue());
  }
}
