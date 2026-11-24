/**
 * Реализация DAO для PostgreSQL через Spring Data JPA (Hibernate).
 *
 * <p>Единственное место в приложении, которое знает про репозитории Spring Data ({@code com.dyadyastem.repository}),
 * {@code saveAndFlush}, блокировки JPA и т. п. При смене хранилища рядом появляется другая реализация тех же
 * интерфейсов из {@code com.dyadyastem.dao}, а этот пакет удаляется или отключается.
 */
package com.dyadyastem.dao.jpa;
