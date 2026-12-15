'use client'

import { flowRowMotionStyle } from '~/utils/v10-motion'

import { FlowActionIcon } from '~/components/common/flow-action-icon'

import { Button, Input, Tooltip } from 'antd'
import { EnvironmentOutlined, LoadingOutlined } from '@ant-design/icons'
import { ShimmerImage } from '~/components/common/shimmer-image'
import { AssetCardCancelIcon } from '~/components/common/asset-card-cancel-icon'
import { BillingQuoteConfirm } from '~/components/common/billing-quote-confirm'
import { shouldShowAssetImageRegenerateAction } from '~/utils/asset-image-action-mode'
import { isStep3ListEditImageDisabled, STEP3_EDIT_IMAGE_GENERATING_TOOLTIP } from '~/utils/step3-edit-image-gate'
import { getSceneName, getScenePrefix } from './scp-row-utils'
import { iconAutGenerate, iconDownload, iconEmptyFail, iconManual, iconPreview, iconReplace } from './scp-icons'
import { ScpPendingFormStrip } from './scp-pending-form-strip'
import type { ScpCtx } from './types'

export function ScpSceneListView({ ctx }: { ctx: ScpCtx }) {
  const sceneGenerationStatus = ctx.sceneGenerationStatus.value
  const sceneImages = ctx.sceneImages.value

  return (
    <div className="scene-generation-view">
      undefined
      <ScpPendingFormStrip
        ctx={ctx}
        cards={ctx.pendingSceneFormCards()}
        keyPrefix="pending-scene"
        hint="以下场景需先「生成形态」后再编辑详情与配图"
        titleIcon={EnvironmentOutlined}
      />
      undefined
      <div className="scene-cards-container">
        undefined
        {ctx.visibleManualScenesList().length > 0 ? (
          <div className="scene-cards-manual">
            {ctx.visibleManualScenesList().map((scene, rowIndex) => (
              <div
                key={`manual-scene-${scene.index}`}
                className="scene-card-wrapper"
                style={flowRowMotionStyle(rowIndex)}
                data-scp-asset-tab="scene"
                data-scp-asset-index={scene.index}
                data-scp-asset-id={ctx.sceneAssetIds.value[scene.index] ?? undefined}
              >
                undefined
                <div className="scene-card-header-bar">
                  <div className="scene-card-title-wrapper">
                    <span className="scene-card-title-prefix">{getScenePrefix(scene.name)}</span>
                    {ctx.editingSceneIndex.value === scene.index ? (
                      <Input
                        value={ctx.editingSceneName.value}
                        onChange={(e) => ctx.editingSceneName.set(e.target.value)}
                        size="small"
                        className="scene-name-input"
                        onBlur={() => ctx.handleSceneNameBlur(scene.index)}
                        onPressEnter={() => ctx.handleSceneNameBlur(scene.index)}
                        onClick={(e) => e.stopPropagation()}
                      />
                    ) : (
                      <span
                        className="scene-card-title-editable"
                        onClick={() => ctx.startEditSceneName(scene.index, scene.name)}
                      >
                        {getSceneName(scene.name)}
                      </span>
                    )}
                  </div>
                  <div className="scene-card-actions-header">
                    <Button size="small" onClick={() => ctx.handleEditSceneSetting(scene.index)}>
                      修改场景设定
                    </Button>
                    {isStep3ListEditImageDisabled(sceneGenerationStatus[scene.index]) ? (
                      <Tooltip title={STEP3_EDIT_IMAGE_GENERATING_TOOLTIP} mouseEnterDelay={0.2}>
                        <span className="scp-edit-image-btn-wrap">
                          <Button size="small" disabled>
                            编辑场景图
                          </Button>
                        </span>
                      </Tooltip>
                    ) : (
                      <Button size="small" onClick={() => ctx.handleEditSceneImage(scene.index)}>
                        编辑场景图
                      </Button>
                    )}
                    <Button size="small" onClick={() => ctx.handleCopyScene(scene.index)}>
                      复制场景
                    </Button>
                    <Button size="small" danger onClick={() => ctx.removeScene(scene.index)}>
                      删除场景
                    </Button>
                  </div>
                </div>
                undefined
                {sceneGenerationStatus[scene.index] === 'generating' ? (
                  <div className="character-form-content scene-image-form-content">
                    <div className="asset-visual-generating-block" role="status" aria-live="polite">
                      <div className="asset-visual-generating-block__shimmer" aria-hidden="true" />
                      <LoadingOutlined spin className="asset-visual-generating-block__icon flow-generation-spinner" />
                      <p className="asset-visual-generating-block__text">正在生成场景图…</p>
                    </div>
                  </div>
                ) : sceneGenerationStatus[scene.index] === 'failed' ? (
                  <div className="character-form-content scene-image-form-content">
                    <div className="scene-card scene-card-failed character-form-generate-failed">
                      <div className="scene-card-failed-content">
                        <div className="scene-card-failed-icon">
                          <img src={iconEmptyFail} alt="" className="scene-card-failed-icon-image" />
                        </div>
                        <div className="scene-card-failed-text">生成失败</div>
                        <BillingQuoteConfirm
                          disabled={!ctx.canAutoGenerateSceneImage(scene.index)}
                          title="确认重新生成该场景图？"
                          resolveRequest={() =>
                            ctx.resolveSceneAutoGenerateBillingRequest(scene.index)
                          }
                          onConfirm={() => ctx.handleAutoGenerateScene(scene.index)}
                        >
                          <Button
                            type="primary"
                            className="scene-card-failed-retry"
                            disabled={!ctx.canAutoGenerateSceneImage(scene.index)}
                          >
                            重新生成
                          </Button>
                        </BillingQuoteConfirm>
                      </div>
                    </div>
                  </div>
                ) : sceneImages[scene.index] && sceneImages[scene.index].length > 0 ? (
                  <div className="scene-card-list">
                    {sceneImages[scene.index].map((img: any, imgIdx: number) => (
                      <div
                        key={`manual-scene-${scene.index}-img-${imgIdx}`}
                        className="scene-card scene-card-auto"
                      >
                        <div className="scene-card-header-with-image">
                          {ctx.editingImageTitleIndex.value === `${scene.index}-${imgIdx}` ? (
                            <Input
                              value={ctx.editingImageTitle.value}
                              onChange={(e) => ctx.editingImageTitle.set(e.target.value)}
                              size="small"
                              className="image-title-input"
                              onBlur={() => ctx.handleImageTitleBlur(scene.index, imgIdx)}
                              onPressEnter={() => ctx.handleImageTitleBlur(scene.index, imgIdx)}
                              onClick={(e) => e.stopPropagation()}
                            />
                          ) : (
                            <span
                              className="scene-card-title-editable"
                              onClick={() =>
                                ctx.startEditImageTitle(
                                  scene.index,
                                  imgIdx,
                                  img.title || `场景图${imgIdx + 1}`
                                )
                              }
                            >
                              {img.title || `场景图${imgIdx + 1}`}
                            </span>
                          )}
                          <AssetCardCancelIcon
                            label="取消场景"
                            onClick={() => ctx.handleDeleteSceneImageByIndex(scene.index, imgIdx)}
                          />
                        </div>
                        <div className="scene-card-image-body">
                          <ShimmerImage
                            src={img.url}
                            imgClass="scene-main-image"
                            objectFit="cover"
                            revealDirection="fade"
                            onClick={() => ctx.handleEditSceneImageWithIndex(scene.index, imgIdx)}
                          />
                        </div>
                        <div className="scene-card-image-footer asset-action-footer">
                          <Button
                            icon={<FlowActionIcon src={iconPreview} className="footer-action-icon" />}
                            onClick={() => ctx.handlePreviewSceneImageByIndex(scene.index, imgIdx)}
                          >
                            预览
                          </Button>
                          {shouldShowAssetImageRegenerateAction(
                            img,
                            ctx.canAutoGenerateSceneImage(scene.index)
                          ) ? (
                            <BillingQuoteConfirm
                              title="确认重新生成该场景图？"
                              resolveRequest={() => {
                                const formId = Number(
                                  (img as { rpsFormId?: unknown }).rpsFormId
                                )
                                return ctx.resolveSceneAutoGenerateBillingRequest(
                                  scene.index,
                                  Number.isFinite(formId) && formId > 0 ? formId : undefined
                                )
                              }}
                              onConfirm={() =>
                                ctx.handleSceneImageMiddleActionByIndex(scene.index, imgIdx)
                              }
                            >
                              <Button
                                icon={
                                  <FlowActionIcon
                                    src={iconAutGenerate}
                                    className="footer-action-icon"
                                  />
                                }
                              >
                                重新生成
                              </Button>
                            </BillingQuoteConfirm>
                          ) : (
                            <Button
                              icon={
                                <FlowActionIcon src={iconReplace} className="footer-action-icon" />
                              }
                              onClick={() =>
                                ctx.handleSceneImageMiddleActionByIndex(scene.index, imgIdx)
                              }
                            >
                              替换
                            </Button>
                          )}
                          <Button
                            icon={<FlowActionIcon src={iconDownload} className="footer-action-icon" />}
                            onClick={() => ctx.handleDownloadSceneImageByIndex(scene.index, imgIdx)}
                          >
                            下载
                          </Button>
                        </div>
                      </div>
                    ))}
                  </div>
                ) : (
                  <div className="character-form-content scene-image-form-content">
                    <div className="character-form-card manual-generate-card">
                      <div className="asset-generate-card__actions">
                        <BillingQuoteConfirm
                          disabled={
                            !ctx.canAutoGenerateSceneImage(scene.index) ||
                            sceneGenerationStatus[scene.index] === 'generating'
                          }
                          title="确认生成该场景图？"
                          resolveRequest={() =>
                            ctx.resolveSceneAutoGenerateBillingRequest(scene.index)
                          }
                          onConfirm={() => ctx.handleAutoGenerateScene(scene.index)}
                        >
                          <Button
                            className="asset-generate-card__action"
                            disabled={
                              !ctx.canAutoGenerateSceneImage(scene.index) ||
                              sceneGenerationStatus[scene.index] === 'generating'
                            }
                          >
                            <FlowActionIcon
                              src={iconAutGenerate}
                              className="asset-generate-card__action-icon"
                              aria-hidden="true"
                            />
                            自动生成
                          </Button>
                        </BillingQuoteConfirm>
                        <div className="asset-generate-card__or">或</div>
                        <Button
                          className="asset-generate-card__action"
                          onClick={() => ctx.handleImportSceneImage(scene.index)}
                        >
                          <FlowActionIcon
                            src={iconManual}
                            className="asset-generate-card__action-icon"
                            aria-hidden="true"
                          />
                          图片导入
                        </Button>
                      </div>
                    </div>
                  </div>
                )}
              </div>
            ))}
          </div>
        ) : null}
      </div>
    </div>
  )
}
