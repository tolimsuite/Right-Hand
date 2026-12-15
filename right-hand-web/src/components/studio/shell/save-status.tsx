import {useTranslation} from '@/locales'
import {CloudSyncOutlined} from '@ant-design/icons';
import {Tag} from 'antd';
import {useUiStore as useStudioUiStore} from "@/stores/canvas/ui";

type SaveStatusValue = 'idle' | 'saving' | 'saved' | 'error';

const SAVE_LABEL_KEYS: Record<SaveStatusValue, string> = {
    idle: 'components.studio.shell.save.status.1a84034b',
    saving: 'components.studio.shell.save.status.d461cee9',
    saved: 'components.studio.shell.save.status.3301b8f9',
    error: 'components.studio.shell.save.status.bf2ff699',
};

export function SaveStatus() {
    const translate = useTranslation()
    const state = useStudioUiStore((store) => store.saveStatus);
    return (
        <Tag
            variant="filled"
            color={state === 'error' ? 'error' : state === 'saving' ? 'processing' : 'success'}
            icon={<CloudSyncOutlined/>}
        >
            {translate(SAVE_LABEL_KEYS[state])}
        </Tag>
    );
}
