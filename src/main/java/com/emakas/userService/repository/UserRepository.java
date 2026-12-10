package com.emakas.userService.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.emakas.userService.model.User;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends CoreRepository<User, UUID> {

	Optional<User> getByUserName(String user);
	Optional<User> findById(UUID id);
	boolean existsUserByEmailOrUserName(String email, String userName);

    @Modifying
    @Query("update User u set u.password = :newHash where u.id = :id and u.password = :currentHash")
    int replacePassword(@Param("id") UUID id, @Param("currentHash") String currentHash,
                        @Param("newHash") String newHash);

}
