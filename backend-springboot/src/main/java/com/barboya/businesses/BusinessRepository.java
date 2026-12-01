package com.barboya.businesses;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BusinessRepository extends JpaRepository<Business, UUID> {

    Optional<Business> findByOwnerId(UUID ownerId);

    /** Un comercio encontrado y el precio mas bajo que responde a la busqueda. */
    interface Match {
        UUID getId();

        Integer getFromPrice();
    }

    /**
     * Solo comercios cuya cuenta fue aprobada. El texto, ya en minusculas y con
     * comodines, se busca en el nombre del comercio o de sus productos.
     *
     * <p>El precio es el del producto mas barato que coincide con el texto
     * o, si solo coincide el nombre del comercio, el mas barato de su menu. La
     * distancia para ordenar es una aproximacion plana ({@code scale} es el coseno de
     * la latitud), suficiente dentro de un municipio.
     */
    @Query(value = """
            select b.id as id, offer.price as fromPrice
            from businesses b
            join users u on u.id = b.owner_id and u.status = 'ACTIVE'
            cross join lateral (
                select count(*) filter (where lower(p.name) like :pattern escape '!') as matches,
                       case
                           when count(*) filter (where lower(p.name) like :pattern escape '!') > 0
                               then min(p.price_cop) filter (where lower(p.name) like :pattern escape '!'
                                                             and (p.stock is null or p.stock > 0))
                           else min(p.price_cop) filter (where p.stock is null or p.stock > 0)
                       end as price
                from products p
                where p.business_id = b.id and p.archived = false and p.available = true
            ) offer
            where (cast(:category as varchar) is null or b.category = cast(:category as varchar))
              and (lower(b.name) like :pattern escape '!' or offer.matches > 0)
              and (cast(:maxPrice as integer) is null or offer.price <= cast(:maxPrice as integer))
            order by
                case when :sort = 'NEAREST'
                     then power(b.latitude - cast(:latitude as double precision), 2)
                          + power((b.longitude - cast(:longitude as double precision))
                                  * cast(:scale as double precision), 2) end asc nulls last,
                case when :sort = 'CHEAPEST' then offer.price end asc nulls last,
                b.accepting_orders desc, b.name, b.id""",
            countQuery = """
            select count(*)
            from businesses b
            join users u on u.id = b.owner_id and u.status = 'ACTIVE'
            where (cast(:category as varchar) is null or b.category = cast(:category as varchar))
              and (lower(b.name) like :pattern escape '!'
                   or exists (select 1 from products p where p.business_id = b.id and p.archived = false
                              and p.available = true and lower(p.name) like :pattern escape '!'))
              and (cast(:maxPrice as integer) is null or (
                   select case
                              when count(*) filter (where lower(p.name) like :pattern escape '!') > 0
                                  then min(p.price_cop) filter (where lower(p.name) like :pattern escape '!'
                                                                and (p.stock is null or p.stock > 0))
                              else min(p.price_cop) filter (where p.stock is null or p.stock > 0)
                          end
                   from products p
                   where p.business_id = b.id and p.archived = false and p.available = true)
                   <= cast(:maxPrice as integer))""",
            nativeQuery = true)
    Page<Match> search(@Param("pattern") String pattern, @Param("category") String category,
                       @Param("maxPrice") Integer maxPrice, @Param("sort") String sort,
                       @Param("latitude") Double latitude, @Param("longitude") Double longitude,
                       @Param("scale") Double scale, Pageable pageable);
}
