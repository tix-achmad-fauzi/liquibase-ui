package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import java.util.List;
import java.util.Optional;

/**
 * Persistence of local users. Usernames are passed normalized (lower-case) and are unique.
 */
public interface UserAccountRepository {

  long count();

  Optional<UserAccount> findById(UserId id);

  Optional<UserAccount> findByUsername(String normalizedUsername);

  /** All users ordered by username. */
  List<UserAccount> findAll();

  /** @throws io.github.liquibaseui.core.error.CoreException {@code USERNAME_TAKEN} on a duplicate username */
  void insert(UserAccount account);

  /** @throws io.github.liquibaseui.core.error.CoreException {@code USER_NOT_FOUND} when the id does not exist */
  void update(UserAccount account);

  /**
   * Atomically inserts {@code account} only while no user exists (one transaction, so two
   * concurrent first-setup requests create exactly one ADMIN).
   *
   * @throws io.github.liquibaseui.core.error.CoreException {@code SETUP_ALREADY_COMPLETED} when a user exists
   */
  void insertFirstAdmin(UserAccount account);
}
