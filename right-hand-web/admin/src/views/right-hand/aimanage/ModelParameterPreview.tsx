import React from 'react';
import { Button, Card, Form, Input, InputNumber, Select, Space, Switch, Typography } from 'antd';
import type { ConfigValue } from './StructuredValueEditor';
import StructuredValueEditor from './StructuredValueEditor';
import type { ModelParameter, ModelParameterRule } from './modelDefinition';
import { MATERIAL_STATISTICS } from './modelDefinition';
import { previewActions, previewDefaults } from './modelParameterPreviewRules';

const ordered = (value: unknown): unknown => Array.isArray(value) ? value.map(ordered) : value && typeof value === 'object'
  ? Object.fromEntries(Object.keys(value).sort().map((key) => [key, ordered((value as Record<string, unknown>)[key])])) : value;
const equalChoice = (left: unknown, right: unknown) => JSON.stringify(ordered(left)) === JSON.stringify(ordered(right));

const TILE_WIDGETS = new Set(['choice-tiles', 'quality-tiles', 'count-tiles', 'background-tiles', 'output-format-tiles']);
const TOGGLE_WIDGETS = new Set(['audio-toggle', 'watermark-toggle']);
const BACKGROUND_CHOICE_LABELS: Record<string, string> = { auto: '自动', transparent: '透明', opaque: '不透明' };

const choiceValue = (choice: ConfigValue): ConfigValue => {
  if (choice !== null && typeof choice === 'object' && !Array.isArray(choice) && 'value' in choice) {
    return choice.value === undefined ? null : choice.value;
  }
  return choice;
};

const choiceValueText = (value: ConfigValue): string => typeof value === 'object' && value !== null ? JSON.stringify(value) : String(value);

const choiceLabel = (field: ModelParameter, choice: ConfigValue, index: number): string => {
  const value = choiceValue(choice);
  if (typeof value === 'boolean') return value ? '开启' : '关闭';
  if (field.type === 'boolean' && (value === 'true' || value === 'false')) return value === 'true' ? '开启' : '关闭';
  const wrapped = choice !== null && typeof choice === 'object' && !Array.isArray(choice);
  const existing = wrapped && typeof (choice as Record<string, unknown>).label === 'string'
    ? (choice as Record<string, unknown>).label as string : undefined;
  const name = field.name.toLowerCase();
  const text = existing ?? (typeof value === 'object' && value !== null ? '选项 ' + (index + 1) : choiceValueText(value));
  if (typeof value === 'string') {
    if ((field.widget === 'background-tiles' || name === 'background') && BACKGROUND_CHOICE_LABELS[value]) return BACKGROUND_CHOICE_LABELS[value];
    if (field.widget === 'output-format-tiles' || name === 'output_format' || name === 'outputformat') return text.toUpperCase();
    if ((field.widget === 'aspect-ratio' || name === 'aspect_ratio' || name === 'aspectratio' || name === 'ratio') && value === 'adaptive') return '自适应';
  }
  return text;
};

const aspectRatioShape = (choice: ConfigValue): { width: number; height: number } | undefined => {
  const value = choiceValue(choice);
  if (typeof value !== 'string') return undefined;
  const parts = value.trim().toLowerCase().split(/[:x×/]/);
  if (parts.length !== 2) return undefined;
  const widthValue = Number(parts[0]);
  const heightValue = Number(parts[1]);
  if (!(widthValue > 0) || !(heightValue > 0)) return undefined;
  const ratio = widthValue / heightValue;
  const longest = 22;
  return ratio >= 1
    ? { width: longest, height: Math.max(6, Math.round(longest / ratio)) }
    : { width: Math.max(6, Math.round(longest * ratio)), height: longest };
};

const IMAGE_RATIO_FIELDS = new Set(['ratio', 'aspect_ratio', 'aspectRatio']);
const IMAGE_COUNT_FIELDS = new Set(['n', 'expectedImageCount']);
const IMAGE_QUALITY_FIELDS = new Set(['size', 'resolution', 'quality', 'area']);

const projectGenericImageField = (field: ModelParameter): ModelParameter | null => {
  const name = field.name;
  const widget = String(field.widget || '').toLowerCase();
  const numeric = field.type === 'number' || field.type === 'integer';
  if (field.properties?.length) {
    const properties = field.properties.map(projectGenericImageField).filter((child): child is ModelParameter => Boolean(child));
    if (properties.length) return { ...field, properties };
  }
  if (IMAGE_RATIO_FIELDS.has(name) || widget === 'aspect-ratio') return field;
  if ((IMAGE_COUNT_FIELDS.has(name) || widget === 'count-tiles') && (numeric || field.choices?.length)) return field;
  if (IMAGE_QUALITY_FIELDS.has(name) || widget === 'custom-size') return field;
  if (name === 'background' || name === 'output_format' || name === 'output_compression') return field;
  if ((name === 'watermark' || name === 'aigc_watermark') && field.type === 'boolean') return field;
  if (name === 'negative_prompt' || name === 'negativePrompt') return field;
  return null;
};

function NegativePromptPreviewInput({ value, disabled, onChange }: { value: unknown; disabled: boolean; onChange: (value: ConfigValue) => void }) {
  const [expanded, setExpanded] = React.useState(false);
  const id = React.useId();
  return <Space direction="vertical" style={{ width: '100%' }}>
    <Input.TextArea id={id} aria-label="反向提示词" disabled={disabled} rows={expanded ? 8 : 3}
      value={typeof value === 'string' ? value : ''} onChange={(event) => onChange(event.target.value)} />
    <Button type="link" size="small" aria-expanded={expanded} aria-controls={id} style={{ alignSelf: 'flex-end', paddingInline: 4 }}
      onClick={() => setExpanded(open => !open)}>{expanded ? '收起' : '拉高输入框'}</Button>
  </Space>;
}

export default function ModelParameterPreview({ fields, value, onChange, rules = [], actions, prefix = '', disabled = false, showMaterialStatistics = true, errors = {}, skipDefaults = false, rawValue = value, genericImage = false }: { fields: ModelParameter[]; value: Record<string, ConfigValue>; onChange: (value: Record<string, ConfigValue>) => void; rules?: ModelParameterRule[]; actions?: ModelParameterRule['actions']; prefix?: string; disabled?: boolean; showMaterialStatistics?: boolean; errors?: Record<string, string>; skipDefaults?: boolean; rawValue?: Record<string, ConfigValue>; genericImage?: boolean }) {
  const usesStatistics = showMaterialStatistics && prefix === '' && rules.some((rule) => JSON.stringify(rule).includes('materials.'));
  const statistics = { ...Object.fromEntries(MATERIAL_STATISTICS.map((item) => [item.value.split('.')[1], 0])),
    ...(value.materials && typeof value.materials === 'object' && !Array.isArray(value.materials) ? value.materials : {}) };
  const defaults = skipDefaults ? value : previewDefaults(fields, usesStatistics ? { ...value, materials: statistics } : value);
  const constraints = actions || previewActions(showMaterialStatistics ? rules : rules.filter((rule) => !JSON.stringify(rule).includes('materials.')), defaults);
  const visibleFields = genericImage && prefix === '' ? fields.map(projectGenericImageField).filter((field): field is ModelParameter => Boolean(field)) : fields;
  return <>{usesStatistics && <Card size="small" title="预览素材统计" extra="实际提交时由服务端核验素材后计算"><Space wrap>{MATERIAL_STATISTICS.map((item) => <Form.Item key={item.value} label={item.label}><InputNumber min={0} value={Number(statistics[item.value.split('.')[1]] || 0)} onChange={(next) => onChange({ ...value, materials: { ...statistics, [item.value.split('.')[1]]: next || 0 } })} /></Form.Item>)}</Space></Card>}{visibleFields.map((field) => {
    if (field.widget === 'hidden') return null;
    const rulesForField = constraints.filter((action) => action.field === prefix + field.name);
    const fixed = rulesForField.find((action) => action.operator === 'fixed');
    const forbidden = rulesForField.some((action) => action.operator === 'forbidden');
    const locked = disabled || forbidden || Boolean(fixed);
    const current = fixed ? fixed.value : (forbidden || skipDefaults ? rawValue[field.name] : defaults[field.name]);
    const rawField = rawValue[field.name];
    const rawObject = rawField && typeof rawField === 'object' && !Array.isArray(rawField) ? rawField as Record<string, ConfigValue> : {};
    const minimum = Math.max(field.minimum ?? -Infinity, ...rulesForField.filter((a) => a.operator === 'minimum').map((a) => Number(a.value)));
    const maximum = Math.min(field.maximum ?? Infinity, ...rulesForField.filter((a) => a.operator === 'maximum').map((a) => Number(a.value)));
    let choices = field.choices;
    for (const action of rulesForField.filter((a) => a.operator === 'choices')) if (Array.isArray(action.value)) choices = choices ? choices.filter((choice) => (action.value as ConfigValue[]).some((allowed) => equalChoice(allowed, choice))) : action.value;
    const change = (next: ConfigValue) => onChange({ ...value, [field.name]: next });
    const multiple = field.type === 'array';
    const choiceActive = (option: ConfigValue): boolean => multiple
      ? Array.isArray(current) && current.some((item) => equalChoice(item, option))
      : equalChoice(current, option);
    const pickChoice = (option: ConfigValue) => {
      if (!multiple) { change(option); return; }
      const list = Array.isArray(current) ? current : [];
      change(list.some((item) => equalChoice(item, option))
        ? list.filter((item) => !equalChoice(item, option))
        : [...list, option]);
    };
    const numericControl = <InputNumber disabled={locked} min={Number.isFinite(minimum) ? minimum : undefined} max={Number.isFinite(maximum) ? maximum : undefined} step={field.step || 1} precision={field.type === 'integer' ? 0 : undefined} value={typeof current === 'number' ? current : undefined} onChange={(next) => { if (next !== null) change(next); }} addonAfter={field.unit} />;
    const choiceTiles = (options: ConfigValue[]) => <div role="group" aria-label={field.label}><Space wrap size={[8, 8]}>{options.map((option, index) => {
      const active = choiceActive(option);
      return <Button key={index} size="small" disabled={locked} type={active ? 'primary' : 'default'} aria-pressed={active} onClick={() => pickChoice(option)}>{choiceLabel(field, option, index)}</Button>;
    })}</Space></div>;
    const widget = field.widget;
    let widgetChoices: ConfigValue[] | undefined = choices ?? (field.type === 'boolean' ? [true, false] : undefined);
    if (!widgetChoices && widget === 'count-tiles' && (field.type === 'number' || field.type === 'integer')) {
      const countMin = Math.max(1, Math.ceil(Number.isFinite(minimum) ? minimum : 1));
      const countMax = Number.isFinite(maximum) ? Math.floor(maximum) : NaN;
      if (Number.isFinite(countMax) && countMax >= countMin && countMax - countMin <= 100) {
        widgetChoices = Array.from({ length: countMax - countMin + 1 }, (_, index) => countMin + index);
      }
    }
    let control: React.ReactNode;
    if (genericImage && (field.name === 'negative_prompt' || field.name === 'negativePrompt')) control = <NegativePromptPreviewInput value={current} disabled={locked} onChange={change} />;
    else if (field.alternatives?.length) control = <StructuredValueEditor label={field.label} disabled={locked} value={current ?? null} onChange={change} />;
    else if (widget && (TILE_WIDGETS.has(widget) || TOGGLE_WIDGETS.has(widget) || widget === 'aspect-ratio') && widgetChoices) {
      if (!widgetChoices.length) control = <Typography.Text type="secondary">当前条件下无可用选项</Typography.Text>;
      else if (widget === 'aspect-ratio') control = <div role="group" aria-label={field.label}><Space wrap size={[8, 8]}>{widgetChoices.map((option, index) => {
        const active = choiceActive(option);
        const shape = aspectRatioShape(option);
        return <Button key={index} size="small" disabled={locked} type={active ? 'primary' : 'default'} aria-pressed={active} onClick={() => pickChoice(option)}>
          {shape && <span aria-hidden style={{ display: 'inline-block', width: shape.width, height: shape.height, marginRight: 6, verticalAlign: 'middle', border: '1.5px solid currentColor', borderRadius: 2 }} />}
          <span>{choiceLabel(field, option, index)}</span>
        </Button>;
      })}</Space></div>;
      else if (TOGGLE_WIDGETS.has(widget)) control = <div role="group" aria-label={field.label}><Space.Compact>{widgetChoices.map((option, index) => {
        const active = choiceActive(option);
        return <Button key={index} size="small" disabled={locked} type={active ? 'primary' : 'default'} aria-pressed={active} onClick={() => pickChoice(option)}>{choiceLabel(field, option, index)}</Button>;
      })}</Space.Compact></div>;
      else control = choiceTiles(widgetChoices);
    }
    else if (widget === 'duration-slider' && (field.type === 'number' || field.type === 'integer')) {
      if (choices !== undefined && !choices.length) control = <Typography.Text type="secondary">当前条件下无可用选项</Typography.Text>;
      else control = choices?.length ? choiceTiles(choices) : numericControl;
    }
    else if (choices) {
      const available = choices;
      const keyOf = (value: unknown) => { const index = available.findIndex((choice) => equalChoice(choice, value)); return index < 0 ? undefined : String(index); };
      const selected = field.type === 'array' ? (Array.isArray(current) ? current : []).map(keyOf).filter((key) => key !== undefined) : keyOf(current);
      control = <Select disabled={locked || !available.length} placeholder={available.length ? undefined : '当前条件下无可用选项'} mode={field.type === 'array' ? 'multiple' : undefined} value={selected} options={available.map((option, index) => ({ value: String(index), label: choiceLabel(field, option, index) }))} onChange={(next) => change(Array.isArray(next) ? next.map((key) => available[Number(key)]) : available[Number(next)])} />;
    }
    else if (field.type === 'boolean') control = <Switch disabled={locked} checked={current === true} onChange={change} />;
    else if (field.type === 'number' || field.type === 'integer') control = numericControl;
    else if (field.type === 'object') control = <ModelParameterPreview disabled={locked} fields={field.properties || []} value={current && typeof current === 'object' && !Array.isArray(current) ? current : {}} rawValue={rawObject} onChange={change} actions={constraints} errors={errors} prefix={prefix + field.name + '.'} skipDefaults={skipDefaults || forbidden} genericImage={genericImage} />;
    else if (field.type === 'array' && field.items) {
      const list = Array.isArray(current) ? current : [];
      const item = field.items;
      const initial: ConfigValue = item.defaultValue ?? (item.type === 'object' ? {} : item.type === 'array' ? [] : item.type === 'boolean' ? false : item.type === 'string' ? '' : 0);
      control = <Space direction="vertical" style={{ width: '100%' }}>{list.map((entry, index) => <Card key={index} size="small" title={'第 ' + (index + 1) + ' 项'} extra={<Button disabled={locked} onClick={() => change(list.filter((_, i) => i !== index))}>删除</Button>}><ModelParameterPreview disabled={locked} fields={[item]} value={{ [item.name]: entry }} onChange={(next) => change(list.map((old, i) => i === index ? next[item.name] : old))} skipDefaults={skipDefaults || forbidden} /></Card>)}<Button disabled={locked || list.length >= maximum} onClick={() => change([...list, initial])}>添加列表项</Button></Space>;
    }
    else if (field.widget === 'textarea') control = <Input.TextArea disabled={locked} value={typeof current === 'string' ? current : ''} onChange={(e) => change(e.target.value)} />;
    else control = <Input disabled={locked} value={typeof current === 'string' ? current : ''} onChange={(e) => change(e.target.value)} placeholder={field.materialRole ? '输入素材地址预览参数' : undefined} />;
    const error = errors[prefix + field.name] || Object.entries(errors).find(([path]) => path.startsWith(prefix + field.name + '['))?.[1];
    return <Form.Item key={field.name} label={genericImage && (field.name === 'negative_prompt' || field.name === 'negativePrompt') ? '反向提示词' : field.label} validateStatus={error ? 'error' : undefined} help={error} required={field.required || rulesForField.some((a) => a.operator === 'required')} extra={<>{field.description}{forbidden && ' 当前组合禁用此参数。'}{fixed && ' 当前组合使用固定值。'}{(forbidden || fixed) && value[field.name] != null && <Button size="small" type="link" onClick={() => { const next = { ...value }; delete next[field.name]; onChange(next); }}>清除原值</Button>}</>}>{control}</Form.Item>;
  })}</>;
}
