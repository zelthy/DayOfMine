package com.dayofmine.homepage;

import jakarta.persistence.*;

@Entity @Table(name="homepage_states")
public class HomepageState {
 @Id @Column(name="user_id") public Long userId;
 @Column(nullable=false) public long revision;
 @Lob @Column(name="document_json",nullable=false,columnDefinition="LONGTEXT") public String document;
 @Column(name="mutation_id",length=36) public String mutationId;
 @Column(name="mutation_hash",length=64) public String mutationHash;
}
