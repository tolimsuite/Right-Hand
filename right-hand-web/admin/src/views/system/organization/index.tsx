import React, { useState } from 'react';
import { Tabs } from 'antd';
import { UserOutlined, TeamOutlined } from '@ant-design/icons';

import PageHeader from '@/components/PageHeader';
import UserPage from '@/views/system/user';
import RolePage from '@/views/system/role';

/** 组织与权限：仅保留仍有后端支撑的用户、角色管理页签。 */
export default function OrganizationPage() {
  const [active, setActive] = useState('user');

  return (
    <div className="crud-page">
      <PageHeader title="组织与权限" desc="用户、角色的统一维护入口" />
      <Tabs
        activeKey={active}
        onChange={setActive}
        destroyInactiveTabPane={false}
        items={[
          { key: 'user', label: <span><UserOutlined /> 用户管理</span>, children: active === 'user' ? <UserPage embedded /> : null },
          { key: 'role', label: <span><TeamOutlined /> 角色管理</span>, children: active === 'role' ? <RolePage embedded /> : null }
        ]}
      />
    </div>
  );
}
