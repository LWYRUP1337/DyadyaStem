package com.dyadyastem.dao;

import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.User;

/** Пользователи. Email везде — уже нормализованный (нижний регистр, без пробелов по краям). */
public interface UserDao {

    Optional<User> findById(UUID id);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * Находит пользователя и блокирует его запись до конца текущей транзакции: параллельные транзакции,
     * которые тоже вызовут {@code lockById} для этого пользователя, будут ждать. Используется, чтобы
     * два одновременных запроса не обошли лимит проектов в обработке.
     */
    Optional<User> lockById(UUID id);

    /**
     * Сохраняет нового пользователя сразу (не в конце транзакции), чтобы конфликт email обнаружился здесь же.
     *
     * @throws org.springframework.dao.DuplicateKeyException если email уже занят
     */
    User insert(User user);
}
