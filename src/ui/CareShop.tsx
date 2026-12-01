import { useEffect, useState } from 'react';
import { useAnimalCare } from '../api/care';
import type { CareItem } from '../api/care';
import { auth } from '../api/auth';
import DecorationSprite from '../game/DecorationSprite';
import type { FloorTile } from '../game/FarmFloor';

function ItemImage({ item }: { item: CareItem }) {
  const [sprite, setSprite] = useState<FloorTile | null>(null);
  useEffect(() => {
    let disposed = false; setSprite(null);
    if (item.hasImage) auth<FloorTile>('care-item-image', { id: item.id }).then(value => { if (!disposed) setSprite(value); }).catch(() => {});
    return () => { disposed = true; };
  }, [item.id, item.hasImage]);
  if (sprite?.imageDataUrl && sprite.frameWidth && sprite.frameHeight) {
    const scale = Math.min(64 / sprite.frameWidth, 64 / sprite.frameHeight, 3);
    return <span role="img" aria-label={item.name} style={{ display: 'block', width: sprite.frameWidth * scale, height: sprite.frameHeight * scale }}><DecorationSprite sprite={sprite} /></span>;
  }
  return <span className="care-item-placeholder" aria-hidden="true">{item.type === 'FOOD' ? '밥' : '공'}</span>;
}

export default function CareShop() {
  const care = useAnimalCare();
  return <section className="care-shop"><p>먹이와 장난감을 구입해요. 구입한 아이템은 인벤토리에 보관됩니다.</p>
    {care.loading && <p role="status">상점을 불러오는 중…</p>}
    {care.error && <p role="alert">{care.error} <button className="text-button" onClick={() => void care.refresh()}>다시 불러오기</button></p>}
    {care.message && <p className="care-message" role="status">{care.message}</p>}
    {!care.loading && !care.error && !care.items.length && <p>아직 등록된 상품이 없어요.</p>}
    <ul className="care-shop-list">{care.items.map(item => <li key={item.id}>
      <ItemImage item={item} />
      <span className="pill">{item.type === 'FOOD' ? '먹이' : item.grade + ' 장난감'}</span><h2>{item.name}</h2><p>{item.description}</p>
      <p>{item.type === 'FOOD' ? '포만감 100% 회복' : `쓰다듬기 친밀도 +${item.intimacyGain}%`}</p><p>보유 {item.quantity}개{item.type === 'TOY' ? ` · 장착 ${item.equipped}개` : ''}</p>
      <button className="primary" disabled={care.busy || care.loading} onClick={() => void care.buy(item.id)}>{item.price === '0' ? '무료로 받기' : BigInt(item.price).toLocaleString() + 'P · 구입'}</button>
    </li>)}</ul>
  </section>;
}
