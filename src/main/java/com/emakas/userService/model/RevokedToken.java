package com.emakas.userService.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "revoked_tokens")
public class RevokedToken {
    @Id
    private UUID id;
}
