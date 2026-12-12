package com.dayofmine.homepage;

import jakarta.persistence.*;

@Entity @Table(name="homepage_assets")
public class HomepageAsset {
 @Id @Column(length=36) public String id;
 @Column(name="user_id",nullable=false) public Long userId;
 @Column(nullable=false,length=64) public String sha256;
 @Column(name="byte_size",nullable=false) public long size;
 @Lob @Basic(fetch=FetchType.LAZY) @Column(nullable=false,columnDefinition="MEDIUMBLOB") public byte[] content;
}
