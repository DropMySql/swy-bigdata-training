package com.bigdata.training.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.PageUtils;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.dto.ResetPasswordRequest;
import com.bigdata.training.dto.UserCreateRequest;
import com.bigdata.training.dto.UserUpdateRequest;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.SysRole;
import com.bigdata.training.entity.SysUser;
import com.bigdata.training.entity.SysUserRole;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.SysRoleMapper;
import com.bigdata.training.mapper.SysUserMapper;
import com.bigdata.training.mapper.SysUserRoleMapper;
import com.bigdata.training.vo.UserVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class UserService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final BigdataClusterMapper clusterMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(SysUserMapper userMapper, SysRoleMapper roleMapper, SysUserRoleMapper userRoleMapper,
                       BigdataClusterMapper clusterMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.clusterMapper = clusterMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResult<UserVO> page(Long page, Long size, String keyword, String role, Integer status) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>();
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, value)
                    .or().like(SysUser::getRealName, value)
                    .or().like(SysUser::getEmail, value));
        }
        if (StringUtils.hasText(role)) {
            String roleCode = role.trim().toUpperCase();
            if (!Arrays.asList(Constants.ROLE_ADMIN, Constants.ROLE_TEACHER, Constants.ROLE_STUDENT).contains(roleCode)) {
                throw new BusinessException("角色筛选条件不合法");
            }
            wrapper.inSql(SysUser::getId,
                    "SELECT ur.user_id FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id " +
                            "WHERE r.deleted = 0 AND r.role_code = '" + roleCode + "'");
        }
        if (status != null) {
            wrapper.eq(SysUser::getStatus, status);
        }
        wrapper.orderByDesc(SysUser::getCreateTime);
        Page<SysUser> result = userMapper.selectPage(
                new Page<SysUser>(PageUtils.page(page), PageUtils.size(size, 10, 100)), wrapper);
        List<UserVO> records = new ArrayList<UserVO>();
        for (SysUser user : result.getRecords()) {
            records.add(toVO(user, roleCodes(user.getId())));
        }
        return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public UserVO getVO(Long id) {
        SysUser user = requireUser(id);
        return toVO(user, roleCodes(id));
    }

    public SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return user;
    }

    public List<UserVO> students(String keyword) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>();
        wrapper.eq(SysUser::getStatus, Constants.USER_ENABLED);
        wrapper.inSql(SysUser::getId,
                "SELECT ur.user_id FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id " +
                        "WHERE r.deleted = 0 AND r.role_code = 'STUDENT'");
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getUsername, value).or().like(SysUser::getRealName, value));
        }
        wrapper.orderByAsc(SysUser::getUsername);
        List<SysUser> users = userMapper.selectList(wrapper);
        List<UserVO> records = new ArrayList<UserVO>();
        for (SysUser user : users) {
            records.add(toVO(user, roleCodes(user.getId())));
        }
        return records;
    }

    @Transactional
    public UserVO create(UserCreateRequest request) {
        String username = request.getUsername().trim();
        if (userMapper.selectByUsername(username) != null) {
            throw BusinessException.conflict("用户名已存在");
        }
        List<String> roles = normalizeRoles(request.getRoles());
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRealName(request.getRealName());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setStatus(request.getStatus() == null ? Constants.USER_ENABLED : request.getStatus());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw BusinessException.conflict("用户名已存在");
        }
        replaceRoles(user.getId(), roles);
        return toVO(user, roles);
    }

    @Transactional
    public UserVO update(Long id, UserUpdateRequest request) {
        SysUser user = requireUser(id);
        user.setRealName(request.getRealName());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        if (request.getStatus() != null) {
            if (id.equals(SecurityUtils.userId()) && request.getStatus() == Constants.USER_DISABLED) {
                throw new BusinessException("不能禁用当前登录账号");
            }
            user.setStatus(request.getStatus());
        }
        List<String> currentRoles = roleCodes(id);
        List<String> newRoles = request.getRoles() == null ? currentRoles : normalizeRoles(request.getRoles());
        if (currentRoles.contains(Constants.ROLE_ADMIN) && !newRoles.contains(Constants.ROLE_ADMIN)) {
            if (countAdmins() <= 1) {
                throw new BusinessException("系统至少需要保留一个管理员");
            }
        }
        userMapper.updateById(user);
        replaceRoles(id, newRoles);
        return toVO(requireUser(id), newRoles);
    }

    @Transactional
    public void delete(Long id) {
        if (id.equals(SecurityUtils.userId())) {
            throw new BusinessException("不能删除当前登录账号");
        }
        SysUser user = requireUser(id);
        if (roleCodes(id).contains(Constants.ROLE_ADMIN) && countAdmins() <= 1) {
            throw new BusinessException("系统至少需要保留一个管理员");
        }
        LambdaQueryWrapper<BigdataCluster> clusterWrapper = new LambdaQueryWrapper<BigdataCluster>();
        clusterWrapper.eq(BigdataCluster::getOwnerId, id)
                .in(BigdataCluster::getStatus, Collections.singletonList(Constants.STATUS_RUNNING));
        Long runningClusters = clusterMapper.selectCount(clusterWrapper);
        if (runningClusters != null && runningClusters > 0) {
            throw BusinessException.conflict("该用户仍有运行中的实训集群，请先停止或删除集群");
        }
        userMapper.deleteById(id);
        LambdaQueryWrapper<SysUserRole> roleWrapper = new LambdaQueryWrapper<SysUserRole>();
        roleWrapper.eq(SysUserRole::getUserId, id);
        userRoleMapper.delete(roleWrapper);
    }

    public void resetPassword(Long id, ResetPasswordRequest request) {
        SysUser user = requireUser(id);
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userMapper.updateById(user);
    }

    public void changePassword(Long id, String oldPassword, String newPassword) {
        SysUser user = requireUser(id);
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new BusinessException("原密码不正确");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
    }

    public void updateLastLogin(Long id) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);
    }

    public List<String> roleCodes(Long userId) {
        List<SysRole> roles = roleMapper.selectByUserId(userId);
        List<String> codes = new ArrayList<String>();
        for (SysRole role : roles) {
            codes.add(role.getRoleCode());
        }
        return codes;
    }

    public List<String> allRoleCodes() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        List<String> codes = new ArrayList<String>();
        for (SysRole role : roles) {
            codes.add(role.getRoleCode());
        }
        return codes;
    }

    public List<Map<String, Object>> roleOptions() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        List<Map<String, Object>> options = new ArrayList<Map<String, Object>>();
        for (SysRole role : roles) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("code", role.getRoleCode());
            item.put("name", role.getRoleName());
            item.put("description", role.getDescription());
            options.add(item);
        }
        return options;
    }

    public long countAdmins() {
        return userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .inSql(SysUserRole::getRoleId, "SELECT id FROM sys_role WHERE role_code = 'ADMIN' AND deleted = 0"));
    }

    public UserVO toVO(SysUser user, List<String> roles) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setStatus(user.getStatus());
        vo.setRoles(roles);
        vo.setPrimaryRole(primaryRole(roles));
        vo.setLastLoginTime(user.getLastLoginTime());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }

    private String primaryRole(List<String> roles) {
        if (roles.contains(Constants.ROLE_ADMIN)) {
            return Constants.ROLE_ADMIN;
        }
        if (roles.contains(Constants.ROLE_TEACHER)) {
            return Constants.ROLE_TEACHER;
        }
        return Constants.ROLE_STUDENT;
    }

    private List<String> normalizeRoles(List<String> requested) {
        List<String> result = new ArrayList<String>();
        if (requested == null || requested.isEmpty()) {
            result.add(Constants.ROLE_STUDENT);
            return result;
        }
        Set<String> allowed = new HashSet<String>(Arrays.asList(
                Constants.ROLE_ADMIN, Constants.ROLE_TEACHER, Constants.ROLE_STUDENT));
        for (String role : requested) {
            if (role == null || !allowed.contains(role)) {
                throw new BusinessException("角色不合法: " + role);
            }
            if (!result.contains(role)) {
                result.add(role);
            }
        }
        return result;
    }

    private void replaceRoles(Long userId, List<String> roleCodes) {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .in(SysRole::getRoleCode, roleCodes));
        if (roles.size() != roleCodes.size()) {
            throw new BusinessException("角色配置不存在");
        }
        LambdaQueryWrapper<SysUserRole> wrapper = new LambdaQueryWrapper<SysUserRole>();
        wrapper.eq(SysUserRole::getUserId, userId);
        userRoleMapper.delete(wrapper);
        for (SysRole role : roles) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(userId);
            relation.setRoleId(role.getId());
            userRoleMapper.insert(relation);
        }
    }
}
