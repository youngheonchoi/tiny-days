import ShelterIntakes from './ShelterIntakes';

export default function AnimalShelter({hasFarm, onRequireFarm}: {
    hasFarm: boolean; onRequireFarm: () => void;
}) {
    return <section className="animal-shelter">
        <div className="shelter-list-heading"><h2>새 가족을 기다리는 동물</h2></div>
        <ShelterIntakes hasFarm={hasFarm} onRequireFarm={onRequireFarm}/>
    </section>;
}
