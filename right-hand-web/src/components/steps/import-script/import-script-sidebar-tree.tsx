'use client'

import {useTranslation} from '@/locales'
import type {AssetCenterCategoryTreeVO} from '@/types/business-api'
import {episodeDisplayLabel} from '@/utils/import-asset-modal-query'
import {assetUrl} from '@/utils/asset-url'
import fileWhiteIconMod from '@/assets/img/icon/file-white.svg'
import fileWhiteSelIconMod from '@/assets/img/icon/flie-white-sel.svg'

const fileWhiteIcon = assetUrl(fileWhiteIconMod)
const fileWhiteSelIcon = assetUrl(fileWhiteSelIconMod)

export type ImportScriptTab = 'current' | 'history' | 'material' | 'shared'

export interface MaterialCategory {
    key: string
    label: string
}

export const MATERIAL_CATEGORIES: MaterialCategory[] = [
    {key: 'scene', label: 'components.steps.import.script.import.script.sidebar.tree.9964fdbf'},
    {key: 'character', label: 'components.steps.import.script.import.script.sidebar.tree.122bb3ba'},
    {key: 'prop', label: 'components.steps.import.script.import.script.sidebar.tree.5ebbfe69'},
    {key: 'file', label: 'components.steps.import.script.import.script.sidebar.tree.0dd12d10'},
    {key: 'pose', label: 'components.steps.import.script.import.script.sidebar.tree.8f82ff1b'},
    {key: 'effect', label: 'components.steps.import.script.import.script.sidebar.tree.c6764b6e'},
    {key: 'expression', label: 'components.steps.import.script.import.script.sidebar.tree.e470b6d0'},
    {key: 'draft', label: 'components.steps.import.script.import.script.sidebar.tree.c29e558b'},
    {key: 'misc', label: 'components.steps.import.script.import.script.sidebar.tree.c271ce4e'},
    {key: 'style', label: 'components.steps.import.script.import.script.sidebar.tree.5b74deba'}
]

export interface ImportScriptSidebarTreeProps {
    activeTab: ImportScriptTab
    displayProjectId: string
    currentProject: {id: string; name: string}
    currentEpisodeCategories: AssetCenterCategoryTreeVO[]
    assetCenterTree: AssetCenterCategoryTreeVO[]
    assetCenterTreeLoading: boolean
    expandedNodes: Record<string, boolean>
    selectedNode: string | null
    onToggleNode: (key: string) => void
    onProjectClick: (key: string, project?: any) => void
    onSelectCurrentCategory: (cat: AssetCenterCategoryTreeVO) => void
    onHistoryProjectClick: (project: AssetCenterCategoryTreeVO) => void
    onHistoryEpisodeClick: (project: AssetCenterCategoryTreeVO, episode: AssetCenterCategoryTreeVO) => void
    onSelectHistoryCategory: (
        project: AssetCenterCategoryTreeVO,
        episode: AssetCenterCategoryTreeVO,
        cat: AssetCenterCategoryTreeVO
    ) => void
    onSelectMaterialLibrary: () => void
    onSelectMaterialCategory: (category: MaterialCategory) => void
}

export function ImportScriptSidebarTree(props: ImportScriptSidebarTreeProps) {
    const translate = useTranslation()
    const materialCategories = MATERIAL_CATEGORIES.map((category) => ({
        ...category,
        label: translate(category.label)
    }))
    const {
        activeTab,
        displayProjectId,
        currentProject,
        currentEpisodeCategories,
        assetCenterTree,
        assetCenterTreeLoading,
        expandedNodes,
        selectedNode
    } = props

    return (
        <div className="document-tree">
            {activeTab === 'current' ? (
                !displayProjectId ? (
                    <p className="tree-empty-hint">
                        {translate('components.steps.import.script.import.script.sidebar.tree.6f07b13a')}
                    </p>
                ) : assetCenterTreeLoading ? (
                    <p className="tree-empty-hint">
                        {translate('components.steps.import.script.import.script.sidebar.tree.6bc9167e')}
                    </p>
                ) : !currentEpisodeCategories.length ? (
                    <p className="tree-empty-hint">
                        {translate('components.steps.import.script.import.script.sidebar.tree.64f7f4f4')}
                    </p>
                ) : (
                    <div className="tree-item">
                        <div
                            className={`tree-node${selectedNode === `project-${displayProjectId}` ? ' active' : ''}`}
                            onClick={(e) => {
                                e.stopPropagation()
                                props.onProjectClick(`project-${displayProjectId}`, currentProject)
                            }}
                        >
                            <span
                                className="tree-icon"
                                onClick={(e) => {
                                    e.stopPropagation()
                                    props.onToggleNode(`project-${displayProjectId}`)
                                }}
                            >
                                {expandedNodes[`project-${displayProjectId}`] ? '▼' : '▶'}
                            </span>
                            <span className="tree-label">{currentProject.name}</span>
                        </div>
                        {expandedNodes[`project-${displayProjectId}`] ? (
                            <div className="tree-children">
                                {currentEpisodeCategories.map((cat) => (
                                    <div
                                        key={`tree-cur-${cat.categoryCode}`}
                                        className={`tree-item${
                                            selectedNode === `${displayProjectId}-${cat.categoryCode}` ? ' active' : ''
                                        }`}
                                        onClick={() => props.onSelectCurrentCategory(cat)}
                                    >
                                        <div className="tree-node leaf">
                                            <img
                                                className="tree-icon"
                                                src={
                                                    selectedNode === `${displayProjectId}-${cat.categoryCode}`
                                                        ? fileWhiteSelIcon
                                                        : fileWhiteIcon
                                                }
                                                alt=""
                                            />
                                            <span className="tree-label">{cat.categoryName || cat.categoryCode}</span>
                                        </div>
                                    </div>
                                ))}
                            </div>
                        ) : null}
                    </div>
                )
            ) : activeTab === 'history' ? (
                assetCenterTreeLoading ? (
                    <p className="tree-empty-hint">
                        {translate('components.steps.import.script.import.script.sidebar.tree.6bc9167e')}
                    </p>
                ) : !assetCenterTree.length ? (
                    <p className="tree-empty-hint">
                        {translate('components.steps.import.script.import.script.sidebar.tree.df677efe')}
                    </p>
                ) : (
                    <>
                        {assetCenterTree.map((project) => (
                            <div key={`tree-p-${project.projectId}`} className="tree-item">
                                <div
                                    className={`tree-node${
                                        selectedNode === `project-${project.projectId}` ? ' active' : ''
                                    }`}
                                    onClick={(e) => {
                                        e.stopPropagation()
                                        props.onHistoryProjectClick(project)
                                    }}
                                >
                                    <span
                                        className="tree-icon"
                                        onClick={(e) => {
                                            e.stopPropagation()
                                            props.onToggleNode(`project-${project.projectId}`)
                                        }}
                                    >
                                        {expandedNodes[`project-${project.projectId}`] ? '▼' : '▶'}
                                    </span>
                                    <span className="tree-label">
                                        {project.projectName ||
                                            translate(
                                                'components.steps.import.script.import.script.sidebar.tree.6debc964',
                                                {p0: project.projectId ?? ''}
                                            )}
                                    </span>
                                </div>
                                {expandedNodes[`project-${project.projectId}`] ? (
                                    <div className="tree-children">
                                        {(project.children || []).map((episode) => (
                                            <div
                                                key={`tree-e-${project.projectId}-${episode.episodeId ?? 0}`}
                                                className="tree-item"
                                            >
                                                <div
                                                    className={`tree-node${
                                                        selectedNode ===
                                                        `episode-${project.projectId}-${episode.episodeId ?? 0}`
                                                            ? ' active'
                                                            : ''
                                                    }`}
                                                    onClick={(e) => {
                                                        e.stopPropagation()
                                                        props.onHistoryEpisodeClick(project, episode)
                                                    }}
                                                >
                                                    <span
                                                        className="tree-icon"
                                                        onClick={(e) => {
                                                            e.stopPropagation()
                                                            props.onToggleNode(
                                                                `episode-${project.projectId}-${episode.episodeId ?? 0}`
                                                            )
                                                        }}
                                                    >
                                                        {expandedNodes[
                                                            `episode-${project.projectId}-${episode.episodeId ?? 0}`
                                                        ]
                                                            ? '▼'
                                                            : '▶'}
                                                    </span>
                                                    <span className="tree-label">{episodeDisplayLabel(episode)}</span>
                                                </div>
                                                {expandedNodes[
                                                    `episode-${project.projectId}-${episode.episodeId ?? 0}`
                                                ] ? (
                                                    <div className="tree-children">
                                                        {(episode.children || []).map((cat) => (
                                                            <div
                                                                key={`tree-c-${project.projectId}-${episode.episodeId ?? 0}-${cat.categoryCode}`}
                                                                className={`tree-item${
                                                                    selectedNode ===
                                                                    `${project.projectId}-${episode.episodeId ?? 0}-${cat.categoryCode}`
                                                                        ? ' active'
                                                                        : ''
                                                                }`}
                                                                onClick={() =>
                                                                    props.onSelectHistoryCategory(project, episode, cat)
                                                                }
                                                            >
                                                                <div className="tree-node leaf">
                                                                    <img
                                                                        className="tree-icon"
                                                                        src={
                                                                            selectedNode ===
                                                                            `${project.projectId}-${episode.episodeId ?? 0}-${cat.categoryCode}`
                                                                                ? fileWhiteSelIcon
                                                                                : fileWhiteIcon
                                                                        }
                                                                        alt=""
                                                                    />
                                                                    <span className="tree-label">
                                                                        {cat.categoryName || cat.categoryCode}
                                                                    </span>
                                                                </div>
                                                            </div>
                                                        ))}
                                                    </div>
                                                ) : null}
                                            </div>
                                        ))}
                                    </div>
                                ) : null}
                            </div>
                        ))}
                    </>
                )
            ) : activeTab === 'material' ? (
                <div className="tree-item">
                    <div
                        className={`tree-node${selectedNode === 'material-library' ? ' active' : ''}`}
                        onClick={props.onSelectMaterialLibrary}
                    >
                        <span className="tree-icon">{expandedNodes['material-library'] ? '▼' : '▶'}</span>
                        <span className="tree-label">
                            {translate('components.steps.import.script.import.script.sidebar.tree.ae26058f')}
                        </span>
                    </div>
                    {expandedNodes['material-library'] ? (
                        <div className="tree-children">
                            {materialCategories.map((category) => (
                                <div
                                    key={category.key}
                                    className={`tree-item${
                                        selectedNode === `material-${category.key}` ? ' active' : ''
                                    }`}
                                    onClick={() => props.onSelectMaterialCategory(category)}
                                >
                                    <div className="tree-node leaf">
                                        <img
                                            className="tree-icon"
                                            src={
                                                selectedNode === `material-${category.key}`
                                                    ? fileWhiteSelIcon
                                                    : fileWhiteIcon
                                            }
                                            alt=""
                                        />
                                        <span className="tree-label">{category.label}</span>
                                    </div>
                                </div>
                            ))}
                        </div>
                    ) : null}
                </div>
            ) : activeTab === 'shared' ? (
                <div className="tree-item">
                    <div className="tree-node" onClick={() => props.onToggleNode('shared-assets')}>
                        <span className="tree-icon">{expandedNodes['shared-assets'] ? '▼' : '▶'}</span>
                        <span className="tree-label">
                            {translate('components.steps.import.script.import.script.sidebar.tree.456b5941')}
                        </span>
                    </div>
                    {expandedNodes['shared-assets'] ? (
                        <div className="tree-children">
                            <div className="tree-item">
                                <div className="tree-node leaf">
                                    <img className="tree-icon" src={fileWhiteIcon} alt="" />
                                    <span className="tree-label">
                                        {translate(
                                            'components.steps.import.script.import.script.sidebar.tree.c69b68cd'
                                        )}
                                    </span>
                                </div>
                            </div>
                        </div>
                    ) : null}
                </div>
            ) : null}
        </div>
    )
}

export default ImportScriptSidebarTree
