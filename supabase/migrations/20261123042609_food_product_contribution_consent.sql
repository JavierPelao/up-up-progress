-- Consentimiento explícito: los registros anteriores reciben false, sin asumir permiso para compartir.
ALTER TABLE public.food_products
    ADD COLUMN contribution_requested boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN public.food_products.contribution_requested IS
    'Consentimiento para revisión y publicación en el catálogo compartido; el autor es created_by.';

ALTER TABLE public.food_products DROP CONSTRAINT food_products_visibility_status_check;
ALTER TABLE public.food_products ADD CONSTRAINT food_products_visibility_status_check
    CHECK (visibility_status IN ('private', 'pending_review', 'published', 'rejected'));
ALTER TABLE public.food_products ADD CONSTRAINT food_products_contribution_details_check
    CHECK (NOT contribution_requested OR (
        source = 'manual' AND visibility_status <> 'private'
        AND NULLIF(btrim(brand), '') IS NOT NULL
        AND nutrition_basis IS NOT NULL
        AND energy_kcal_100 IS NOT NULL AND protein_g_100 IS NOT NULL
        AND carbs_g_100 IS NOT NULL AND fat_g_100 IS NOT NULL
    ));

-- Mantener los productos históricos y la política SELECT existente.
-- Solo los administradores del proyecto pueden modificar/publicar: no se concede UPDATE al cliente.
ALTER POLICY "Users can insert pending manual products" ON public.food_products
    WITH CHECK (
        created_by = (SELECT auth.uid()) AND source = 'manual' AND last_synced_at IS NULL
        AND (
            (contribution_requested AND visibility_status = 'pending_review')
            OR (NOT contribution_requested AND visibility_status = 'private')
        )
    );

CREATE FUNCTION public.guard_food_product_publication()
RETURNS trigger
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
BEGIN
    IF NEW.source = 'manual' AND NEW.visibility_status = 'published'
       AND NOT NEW.contribution_requested THEN
        IF TG_OP = 'INSERT' THEN
            RAISE EXCEPTION 'Manual product publication requires contribution consent' USING ERRCODE = '23514';
        ELSIF OLD.visibility_status IS DISTINCT FROM 'published'
           OR OLD.source IS DISTINCT FROM NEW.source
           OR OLD.contribution_requested IS DISTINCT FROM NEW.contribution_requested THEN
            RAISE EXCEPTION 'Manual product publication requires contribution consent' USING ERRCODE = '23514';
        END IF;
        -- Las filas ya publicadas antes de esta migración conservan su estado, sin inventar consentimiento.
    END IF;
    RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION public.guard_food_product_publication() FROM PUBLIC, anon, authenticated;
CREATE TRIGGER trg_guard_food_product_publication
    BEFORE INSERT OR UPDATE ON public.food_products
    FOR EACH ROW EXECUTE FUNCTION public.guard_food_product_publication();
