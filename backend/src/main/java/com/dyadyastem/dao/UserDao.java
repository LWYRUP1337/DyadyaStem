package com.dyadyastem.dao;

import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.User;

public interface UserDao {

    Optional<User> findById(UUID id);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> lockById(UUID id);

    /**
     * Сохраняет нового пользователя сразу (не в конце транзакции), чтобы конфликт email обнаружился здесь же.
     *
     * @throws org.springframework.dao.DuplicateKeyException если email уже занят
     */
    User insert(User user);
}
