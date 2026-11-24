package com.dyadyastem.dao.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.User;
import com.dyadyastem.repository.UserRepository;

@Repository
class JpaUserDao implements UserDao {

    private final UserRepository users;

    JpaUserDao(UserRepository users) {
        this.users = users;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return users.findById(id);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return users.findByEmail(email);
    }

    @Override
    public boolean existsByEmail(String email) {
        return users.existsByEmail(email);
    }

    /** {@code select ... for update} через {@code @Lock(PESSIMISTIC_WRITE)} в репозитории. */
    @Override
    public Optional<User> lockById(UUID id) {
        return users.findByIdForUpdate(id);
    }

    /**
     * {@code saveAndFlush} отправляет INSERT сразу, иначе нарушение unique(email) всплыло бы только при коммите.
     * В таблице users единственное ограничение, которое может нарушить новый пользователь, — уникальность email,
     * поэтому переводим общее «нарушена целостность» в конкретное «такой ключ уже есть».
     */
    @Override
    public User insert(User user) {
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("email already exists", e);
        }
    }
}
