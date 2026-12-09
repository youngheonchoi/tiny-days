import ShelterIntakes from './ShelterIntakes';

export default function AnimalShelter({hasFarm, onRequireFarm}: {
    hasFarm: boolean; onRequireFarm: () => void;
}) {
    return <section className="animal-shelter">
        <ShelterIntakes hasFarm={hasFarm} onRequireFarm={onRequireFarm}/>
    </section>;
}
