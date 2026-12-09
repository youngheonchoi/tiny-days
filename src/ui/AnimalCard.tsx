import {useEffect, useRef, useState} from 'react';
import type {ReactNode} from 'react';
import {auth} from '../api/auth';
import DecorationSprite from '../game/DecorationSprite';
import Toast from './Toast';
import type {FloorTile} from '../game/FarmFloor';

export type Animal = {
    id: string;
    name: string;
    description: string;
    active: boolean;
    hasImage: boolean;
    owned?: boolean
};

export default function AnimalCard({
                                       animal,
                                       imageId = animal.id,
                                       owned = false,
                                       collection = false,
                                       silhouette = false,
                                       showDetails = true,
                                       showDescription = true,
                                       cornerAction,
                                       nameAction,
                                       previewAction,
                                       children
                                   }: {
    animal: Animal;
    imageId?: string;
    owned?: boolean;
    collection?: boolean;
    silhouette?: boolean;
    showDetails?: boolean;
    showDescription?: boolean;
    cornerAction?: ReactNode;
    nameAction?: ReactNode;
    previewAction?: ReactNode;
    children?: ReactNode
}) {
    const host = useRef<HTMLLIElement>(null);
    const [visible, setVisible] = useState(false);
    const [preview, setPreview] = useState<FloorTile | null>(null);
    const [error, setError] = useState(false);
    const [retry, setRetry] = useState(0);
    useEffect(() => {
        if (!host.current) return;
        const observer = new IntersectionObserver(entries => {
            if (entries.some(entry => entry.isIntersecting)) {
                setVisible(true);
                observer.disconnect();
            }
        }, {rootMargin: '100px'});
        observer.observe(host.current);
        return () => observer.disconnect();
    }, []);
    useEffect(() => {
        let disposed = false;
        if (!visible || !animal.hasImage) return;
        setError(false);
        auth<FloorTile>(collection ? 'collection-animal-image' : owned ? 'owned-animal-image' : 'shelter-animal-image', {id: imageId}).then(value => {
            if (!disposed) setPreview(value);
        })
                .catch(() => {
                    if (!disposed) setError(true);
                });
        return () => {
            disposed = true;
        };
    }, [visible, imageId, owned, collection, animal.hasImage, retry]);
    const scale = Math.min(92 / (preview?.frameWidth || 48), 92 / (preview?.frameHeight || 48), 3);
    return <li ref={host} className="shelter-animal-card">
        <div className="animal-preview-area">
            <div className={'shelter-animal-preview' + (silhouette ? ' animal-silhouette' : '')} role="img"
                 aria-label={`${animal.name}${silhouette ? ' 미발견 실루엣' : ' 미리보기'}`}>
                {preview?.imageDataUrl ? <span style={{
                            width: (preview.frameWidth || 48) * scale,
                            height: (preview.frameHeight || 48) * scale
                        }}><DecorationSprite sprite={preview}/></span>
                        : <div className="shelter-animal-placeholder">
                            <svg width="34" height="34" viewBox="0 0 32 32" fill="currentColor" aria-hidden="true">
                                <ellipse cx="16" cy="22" rx="8" ry="6"/>
                                <ellipse cx="6" cy="12" rx="3" ry="4"/>
                                <ellipse cx="13" cy="7" rx="3" ry="4"/>
                                <ellipse cx="21" cy="7" rx="3" ry="4"/>
                                <ellipse cx="27" cy="13" rx="3" ry="4"/>
                            </svg>
                            <span>{error ? '이미지 준비 중' : animal.hasImage ? '불러오는 중…' : '이미지 준비 중'}</span></div>}
            </div>
            {cornerAction}
            {previewAction}
        </div>
        {showDetails && !collection && <div className="animal-card-title">
            <h3 title={animal.name}>{animal.name}</h3>
            {nameAction}
        </div>}
        {showDetails && showDescription && animal.description &&
                <p className="shelter-animal-description" title={animal.description}>{animal.description}</p>}
        <Toast message={error ? `${animal.name} 이미지를 불러오지 못했어요.` : ''}
               action={{label: '다시 불러오기', onClick: () => { setError(false); setRetry(value => value + 1); }}}/>
        {children}
    </li>;
}

