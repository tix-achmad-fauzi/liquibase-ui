package io.github.liquibaseui.engine.artifact;

import java.net.URL;
import java.net.URLClassLoader;

final class IsolatedArtifactClassLoader extends URLClassLoader {

  IsolatedArtifactClassLoader(URL url) {
    super(new URL[]{url}, ClassLoader.getPlatformClassLoader());
  }
}
