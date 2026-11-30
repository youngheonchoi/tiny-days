package com.tinydays.backend.farm;
import jakarta.persistence.*;
import java.util.UUID;
import java.time.Instant;
@Entity
@Table(name="gm_farm",uniqueConstraints=@UniqueConstraint(name="uq_gm_farm_member_id",columnNames="member_id"))
public class Farm {
 @Id @Column(name="farm_id",nullable=false) private UUID id;
 @Column(name="member_id",nullable=false) private UUID memberId;
 @Column(nullable=false,length=20) private String name;
 @Column(name="reg_dtm",nullable=false) private Instant createdAt;
 protected Farm(){}
 public Farm(UUID memberId,String name){id=UUID.randomUUID();this.memberId=memberId;this.name=name;createdAt=Instant.now();}
 public String getName(){return name;}
}
