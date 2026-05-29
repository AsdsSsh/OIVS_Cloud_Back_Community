package com.ovis.cloud.userauth.model.user.entitys.dao;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserAdminDAO {

    private String id;
    private String userName;
    private String password;
    private String realName;
    private String email;
}
