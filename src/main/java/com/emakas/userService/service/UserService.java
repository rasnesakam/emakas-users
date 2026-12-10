package com.emakas.userService.service;

import com.emakas.userService.model.User;
import com.emakas.userService.repository.UserRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserService extends CoreService<User, UUID> implements UserDetailsService{
    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    @Autowired
    public UserService(UserRepository repository, PasswordEncoder passwordEncoder) {
        super(repository);
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }
    
    public Optional<User> getByUserName(String userName) {
    	return repository.getByUserName(userName);
    }

    public boolean existsByEmailOrUserName(String email, String userName){
        return this.repository.existsUserByEmailOrUserName(email,userName);
    }


    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        if (currentPassword == null || currentPassword.isEmpty() || newPassword == null
                || newPassword.isBlank() || newPassword.length() < 8
                || newPassword.getBytes(StandardCharsets.UTF_8).length > 72
                || newPassword.equals(currentPassword)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        String currentHash = repository.findById(userId)
                .map(User::getPassword)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if (!passwordEncoder.matches(currentPassword, currentHash)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }

        if (repository.replacePassword(userId, currentHash, passwordEncoder.encode(newPassword)) != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Optional<User> user = repository.getByUserName(username);
        if (user.isEmpty())
            throw new UsernameNotFoundException(String.format("User with username \"%s\" not found",username));

        return org.springframework.security.core.userdetails.User.builder()
                .username(user.get().getUserName())
                .password(user.get().getPassword())
                .build();
    }
}
