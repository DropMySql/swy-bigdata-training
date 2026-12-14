package com.bigdata.training.security;

import com.bigdata.training.entity.SysRole;
import com.bigdata.training.entity.SysUser;
import com.bigdata.training.mapper.SysRoleMapper;
import com.bigdata.training.mapper.SysUserMapper;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;

    public UserDetailsServiceImpl(SysUserMapper userMapper, SysRoleMapper roleMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser user = userMapper.selectByUsername(username);
        if (user == null) {
            throw new UsernameNotFoundException("用户名或密码错误");
        }
        return build(user);
    }

    public LoginUser loadById(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return build(user);
    }

    private LoginUser build(SysUser user) {
        List<SysRole> roleList = roleMapper.selectByUserId(user.getId());
        List<String> roles = new ArrayList<String>();
        for (SysRole role : roleList) {
            roles.add(role.getRoleCode());
        }
        return new LoginUser(user.getId(), user.getUsername(), user.getPassword(),
                user.getRealName(), user.getStatus(), roles);
    }
}
