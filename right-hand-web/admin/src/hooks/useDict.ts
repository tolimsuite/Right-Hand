import type { DictOption } from '@/store/useDictStore';

interface UseDictResult {
  [key: string]: DictOption[];
}

const option = (value: string, label: string, elTagType?: string): DictOption => ({ value, label, elTagType });

/** 旧 RuoYi 系统字典已随后端移除；保留管理端筛选/状态标签所需的本地静态文案。 */
const LOCAL_DICTS: Record<string, DictOption[]> = {
  sys_normal_disable: [option('0', '正常', 'primary'), option('1', '停用', 'danger')],
  sys_user_sex: [option('0', '男'), option('1', '女'), option('2', '未知')],
  sys_notice_type: [option('1', '通知', 'warning'), option('2', '公告', 'success')],
  sys_notice_status: [option('0', '正常', 'primary'), option('1', '关闭', 'danger')],
  sys_yes_no: [option('Y', '是', 'primary'), option('N', '否', 'danger')],
  one_or_zero: [option('1', '是', 'success'), option('0', '否', 'danger')],
  sys_oper_type: [
    option('0', '其他', 'info'), option('1', '新增', 'info'), option('2', '修改', 'info'),
    option('3', '删除', 'danger'), option('4', '授权', 'primary'), option('5', '导出', 'warning'),
    option('6', '导入', 'warning'), option('7', '强退', 'danger'), option('8', '生成代码', 'warning'),
    option('9', '清空数据', 'danger')
  ],
  sys_common_status: [option('0', '成功', 'primary'), option('1', '失败', 'danger')],
  sys_job_group: [option('DEFAULT', '默认'), option('SYSTEM', '系统')],
  sys_job_status: [option('0', '正常', 'primary'), option('1', '暂停', 'danger')]
};

/** 无需再请求已删除的 /system/dict 接口。 */
export function useDict(...dictTypes: string[]): UseDictResult {
  const result: UseDictResult = {};
  dictTypes.forEach((type) => { result[type] = LOCAL_DICTS[type] || []; });
  return result;
}
