import React from 'react';
import { InputNumber, Space } from 'antd';
import type { InputNumberProps } from 'antd';

type Props<T extends string | number> = InputNumberProps<T> & {
  addonBefore?: React.ReactNode;
  addonAfter?: React.ReactNode;
};

export default function InputNumberAddon<T extends string | number>({ addonBefore, addonAfter, ...props }: Props<T>) {
  if (!addonBefore && !addonAfter) return <InputNumber {...props} />;
  return (
    <Space.Compact>
      {addonBefore && <span className="ant-input-group-addon">{addonBefore}</span>}
      <InputNumber {...props} />
      {addonAfter && <span className="ant-input-group-addon">{addonAfter}</span>}
    </Space.Compact>
  );
}
