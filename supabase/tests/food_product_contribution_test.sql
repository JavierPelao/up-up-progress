-- Prueba sintética de autorización y moderación. No usar cuentas ni alimentos reales.
-- Todo, incluidas las dos identidades sintéticas, se revierte con ROLLBACK.
BEGIN;
DO $$
BEGIN
    PERFORM set_config('test.food_owner', gen_random_uuid()::text, true);
    PERFORM set_config('test.food_other', gen_random_uuid()::text, true);
    PERFORM set_config('test.food_private', gen_random_uuid()::text, true);
    PERFORM set_config('test.food_share', gen_random_uuid()::text, true);
    PERFORM set_config('test.food_reject', gen_random_uuid()::text, true);
    PERFORM set_config('test.food_entry', gen_random_uuid()::text, true);
    INSERT INTO auth.users(id) VALUES
        (current_setting('test.food_owner')::uuid), (current_setting('test.food_other')::uuid);
END $$;
SET LOCAL ROLE authenticated;
DO $$
DECLARE changed integer;
BEGIN
    PERFORM set_config('request.jwt.claim.sub', current_setting('test.food_owner'), true);
    PERFORM set_config('request.jwt.claims', json_build_object('sub',current_setting('test.food_owner'),'role','authenticated')::text, true);
    INSERT INTO public.food_products(id,name,source,created_by,visibility_status,contribution_requested,nutrition_basis,
        energy_kcal_100,protein_g_100,carbs_g_100,fat_g_100)
    VALUES (current_setting('test.food_private')::uuid,'Synthetic private','manual',auth.uid(),'private',false,'100g',100,1,2,3);
    INSERT INTO public.food_products(id,name,brand,source,created_by,visibility_status,contribution_requested,
        nutrition_basis,energy_kcal_100,protein_g_100,carbs_g_100,fat_g_100)
    VALUES (current_setting('test.food_share')::uuid,'Synthetic share','Synthetic brand','manual',auth.uid(),'pending_review',true,'100g',100,1,2,3),
        (current_setting('test.food_reject')::uuid,'Synthetic reject','Synthetic brand','manual',auth.uid(),'pending_review',true,'100g',100,1,2,3);
    BEGIN
        INSERT INTO public.food_products(name,source,created_by,visibility_status,contribution_requested)
        VALUES ('Synthetic invalid','manual',auth.uid(),'pending_review',true);
        RAISE EXCEPTION 'Expected missing brand/nutrients rejection';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    BEGIN
        INSERT INTO public.food_products(name,source,created_by,visibility_status)
        VALUES ('Synthetic forged owner','manual',current_setting('test.food_other')::uuid,'private');
        RAISE EXCEPTION 'Expected owner rejection';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.food_products(name,source,created_by,visibility_status)
        VALUES ('Synthetic bypass','manual',auth.uid(),'pending_review');
        RAISE EXCEPTION 'Expected consent/state rejection';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        INSERT INTO public.food_products(name,source,created_by,visibility_status,contribution_requested,
            brand,nutrition_basis,energy_kcal_100,protein_g_100,carbs_g_100,fat_g_100)
        VALUES ('Synthetic self published','manual',auth.uid(),'published',true,'Brand','100g',100,1,2,3);
        RAISE EXCEPTION 'Expected self publication rejection';
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    BEGIN
        UPDATE public.food_products SET visibility_status='published'
        WHERE id=current_setting('test.food_share')::uuid;
        GET DIAGNOSTICS changed = ROW_COUNT;
        IF changed <> 0 THEN RAISE EXCEPTION 'Client updated moderation state'; END IF;
    EXCEPTION WHEN insufficient_privilege THEN NULL;
    END;
    IF (SELECT count(*) FROM public.food_products WHERE id IN
        (current_setting('test.food_private')::uuid,current_setting('test.food_share')::uuid,current_setting('test.food_reject')::uuid)) <> 3
        THEN RAISE EXCEPTION 'Owner cannot read own products'; END IF;
    INSERT INTO public.food_entries(id,user_id,product_id,consumed_on,meal_type,quantity,unit,nutrition_source)
    VALUES (current_setting('test.food_entry')::uuid,auth.uid(),current_setting('test.food_share')::uuid,
        '2026-11-23','lunch',50,'g','catalog');
    PERFORM set_config('request.jwt.claim.sub',current_setting('test.food_other'),true);
    PERFORM set_config('request.jwt.claims',json_build_object('sub',current_setting('test.food_other'),'role','authenticated')::text,true);
    IF EXISTS (SELECT 1 FROM public.food_products WHERE id IN
        (current_setting('test.food_private')::uuid,current_setting('test.food_share')::uuid,current_setting('test.food_reject')::uuid))
        THEN RAISE EXCEPTION 'Unpublished product exposed to another user'; END IF;
END $$;
RESET ROLE;
DO $$
BEGIN
    BEGIN
        UPDATE public.food_products SET visibility_status='published' WHERE id=current_setting('test.food_private')::uuid;
        RAISE EXCEPTION 'Admin published a product without consent';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
    UPDATE public.food_products SET name='Synthetic corrected',energy_kcal_100=120,visibility_status='published'
        WHERE id=current_setting('test.food_share')::uuid;
    UPDATE public.food_products SET visibility_status='rejected' WHERE id=current_setting('test.food_reject')::uuid;
    IF NOT EXISTS (SELECT 1 FROM public.food_products WHERE id=current_setting('test.food_share')::uuid
        AND created_by=current_setting('test.food_owner')::uuid AND contribution_requested)
        THEN RAISE EXCEPTION 'Contributor link lost'; END IF;
    IF NOT EXISTS (SELECT 1 FROM public.food_entries WHERE id=current_setting('test.food_entry')::uuid
        AND product_name_snapshot='Synthetic share' AND energy_kcal_100_snapshot=100)
        THEN RAISE EXCEPTION 'Moderation modified historical snapshots'; END IF;
END $$;
SET LOCAL ROLE authenticated;
DO $$
BEGIN
    IF (SELECT count(*) FROM public.food_products WHERE id IN
        (current_setting('test.food_private')::uuid,current_setting('test.food_share')::uuid,current_setting('test.food_reject')::uuid)) <> 1
        THEN RAISE EXCEPTION 'Other user must only see the published product'; END IF;
    IF NOT EXISTS (SELECT 1 FROM public.food_products WHERE id=current_setting('test.food_share')::uuid
        AND name='Synthetic corrected' AND energy_kcal_100=120)
        THEN RAISE EXCEPTION 'Published corrections not visible'; END IF;
END $$;
RESET ROLE;
ROLLBACK;
SELECT 'PASS: consent, brand, owner, RLS, moderation and historical snapshots; synthetic data rolled back' AS verification;
