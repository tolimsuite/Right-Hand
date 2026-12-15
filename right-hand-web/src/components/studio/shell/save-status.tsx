import { CloudSyncOutlined } from '@ant-design/icons';
import { Tag } from 'antd';
import { useUiStore as useStudioUiStore } from "@/stores/canvas/ui";

type SaveStatusValue = 'idle' | 'saving' | 'saved' | 'error';

const SAVE_LABELS: Record<SaveStatusValue, string> = {
  idle: '本地工作区',
  saving: '保存中',
  saved: '已保存',
  error: '保存失败',
};

export function SaveStatus() {
  const state = useStudioUiStore((store) => store.saveStatus);
  return (
    <Tag
      variant="filled"
      color={state === 'error' ? 'error' : state === 'saving' ? 'processing' : 'success'}
      icon={<CloudSyncOutlined />}
    >
      {SAVE_LABELS[state]}
    </Tag>
  );
}
