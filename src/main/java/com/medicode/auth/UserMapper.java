package com.medicode.auth;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Select("SELECT * FROM app_user WHERE login_id = #{loginId}")
    AppUser findByLoginId(@Param("loginId") String loginId);

    @Select("SELECT * FROM app_user ORDER BY user_id")
    List<AppUser> findAll();

    @Select("SELECT COUNT(*) FROM app_user")
    int count();

    @Insert("INSERT INTO app_user (login_id, password_hash, name, role, role_label) VALUES (#{loginId}, #{passwordHash}, #{name}, #{role}, #{roleLabel})")
    void insert(AppUser user);
}
